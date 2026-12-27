package dev.elifian.avel.common.profiler.record;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.profiler.AvelLagDetector;
import dev.elifian.avel.common.profiler.AvelProfileFrame;
import dev.elifian.avel.common.profiler.AvelProfileScopes;
import dev.elifian.avel.common.profiler.record.AvelRecordingStatus.State;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AvelRecording {
    private static final int RING_FRAMES = 2048;
    private static final int GPU_SETTLE_FRAMES = 6;
    private static final long FLUSH_NANOS = 1_000_000_000L;
    private static final long DISCONTINUITY_NANOS = 5_000_000_000L;
    private static final long NANOS_PER_GC_MILLI = 1_000_000L;
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final long NONE = -1L;

    private final Path file;
    private final long originNanos;
    private final AvelRecordingStatus status;
    private final AvelProfileWriter writer;
    private final AvelStackSampler sampler = new AvelStackSampler(Thread.currentThread());
    private final AvelLagDetector detector = new AvelLagDetector();
    private final AvelRecordedFrame[] ring = new AvelRecordedFrame[RING_FRAMES];
    private final List<GarbageCollectorMXBean> garbageCollectors = ManagementFactory.getGarbageCollectorMXBeans();
    private final Chunk chunk = new Chunk();
    private long nextFrameIndex;
    private long previousFrameEndNanos = NONE;
    private long previousGcNanos;
    private long timelineFlushedIndex;
    private long lastFlushNanos;
    private long detailedFlushedIndex;
    private long samplesFlushedNanos;
    private int writtenStackFrames;
    private int writtenStacks;
    private String pack;

    public AvelRecording(Path file, Map<String, String> metadata) {
        this.file = file;
        this.originNanos = ChaosClock.nanos();
        this.status = new AvelRecordingStatus(this.originNanos);
        this.lastFlushNanos = this.originNanos;
        this.samplesFlushedNanos = this.originNanos;
        for (int i = 0; i < RING_FRAMES; i++) this.ring[i] = new AvelRecordedFrame();
        this.previousGcNanos = totalGcNanos();
        this.writer = new AvelProfileWriter(file);
        this.chunk.write(AvelProfileFormat.MAGIC);
        this.chunk.writeInt(AvelProfileFormat.VERSION);
        for (Map.Entry<String, String> entry : metadata.entrySet()) writeMeta(entry.getKey(), entry.getValue());
        this.pack = metadata.get(AvelProfileFormat.PACK_KEY);
        submitChunk();
    }

    public Path file() {
        return this.file;
    }

    public AvelRecordingStatus status() {
        return this.status;
    }

    public long addFrame(AvelProfileFrame frame, int scopeCount, long frameEndNanos, long pacedFrameNanos, AvelProfileScopes scopes) {
        long gcNanos = totalGcNanos();
        long frameStartNanos = this.previousFrameEndNanos;
        this.previousFrameEndNanos = frameEndNanos;
        long frameGcNanos = gcNanos - this.previousGcNanos;
        this.previousGcNanos = gcNanos;
        if (frameStartNanos == NONE || frameEndNanos - frameStartNanos > DISCONTINUITY_NANOS) {
            flushFrames(scopes, this.nextFrameIndex);
            return NONE;
        }
        long index = this.nextFrameIndex++;
        AvelRecordedFrame recorded = this.ring[slot(index)];
        recorded.index = index;
        recorded.startNanos = frameStartNanos;
        recorded.endNanos = frameEndNanos;
        recorded.gcNanos = frameGcNanos;
        recorded.pacedNanos = pacedFrameNanos;
        recorded.capture(frame, scopeCount);
        recorded.isLag = this.detector.inspect(recorded.durationNanos(), pacedFrameNanos);
        recorded.baselineNanos = this.detector.baselineNanos();
        recorded.thresholdNanos = this.detector.thresholdNanos();
        if (recorded.isLag) onLag(recorded);
        if (frameEndNanos - this.lastFlushNanos > FLUSH_NANOS) {
            flushFrames(scopes, this.nextFrameIndex - GPU_SETTLE_FRAMES);
            flushTimeline();
        }
        return index;
    }

    public void attachGpu(long frameIndex, long[] gpuFrameNanos) {
        if (frameIndex == NONE || frameIndex < this.nextFrameIndex - RING_FRAMES) return;
        AvelRecordedFrame recorded = this.ring[slot(frameIndex)];
        if (recorded.index == frameIndex) recorded.attachGpu(gpuFrameNanos);
    }

    /** Records a pack change after the frames written so far; call after {@link #discontinue}, which flushes them. */
    public void markPack(String newPack) {
        if (newPack.equals(this.pack)) return;
        this.pack = newPack;
        writeMeta(AvelProfileFormat.PACK_KEY, newPack);
        submitChunk();
    }

    public void discontinue(AvelProfileScopes scopes) {
        flushFrames(scopes, this.nextFrameIndex);
        flushTimeline();
        this.previousFrameEndNanos = NONE;
    }

    /** Writes the rest and exports the Perfetto trace on the writer thread. */
    public void close(AvelProfileScopes scopes) {
        this.status.enter(State.SAVING);
        this.sampler.stop();
        if (scopes != null) discontinue(scopes);
        else flushTimeline();
        this.chunk.writeByte(AvelProfileFormat.END);
        submitChunk();
        this.writer.close(this::exportTrace, () -> this.status.enter(State.FAILED));
    }

    private void exportTrace() {
        State outcome = State.FAILED;
        try {
            Path trace = AvelTraceExport.export(this.file);
            Avel.LOGGER.info("Avel profile saved: {} ({} lags), Perfetto trace {} (open in ui.perfetto.dev)", this.file, this.status.lagCount(), trace);
            outcome = State.SAVED;
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot export Avel profile {}", this.file, exception);
        } finally {
            this.status.enter(outcome);
        }
    }

    private void onLag(AvelRecordedFrame lag) {
        this.status.countLag();
        Avel.LOGGER.info(String.format(Locale.ROOT, "Avel lag: frame %.1f ms, typical %.1f ms (recording to %s)", lag.durationNanos() / NANOS_PER_MILLI, lag.baselineNanos / NANOS_PER_MILLI, this.file.getFileName()));
    }

    private void flushFrames(AvelProfileScopes scopes, long endIndex) {
        long firstIndex = Math.max(this.detailedFlushedIndex, this.nextFrameIndex - RING_FRAMES);
        if (firstIndex >= endIndex) return;
        long endNanos = this.ring[slot(endIndex - 1)].endNanos;
        AvelStackSampler.Samples samples = this.sampler.samplesBetween(this.samplesFlushedNanos, endNanos);
        writeScopes(scopes);
        writeStacks(samples);
        for (long index = firstIndex; index < endIndex; index++) writeFrame(this.ring[slot(index)]);
        writeSamples(samples);
        submitChunk();
        this.detailedFlushedIndex = endIndex;
        this.samplesFlushedNanos = endNanos;
    }

    private void flushTimeline() {
        long firstIndex = Math.max(this.timelineFlushedIndex, this.nextFrameIndex - RING_FRAMES);
        int count = (int) (this.nextFrameIndex - firstIndex);
        if (count > 0) {
            this.chunk.writeByte(AvelProfileFormat.TIMELINE);
            this.chunk.writeInt(count);
            for (long index = firstIndex; index < this.nextFrameIndex; index++) {
                AvelRecordedFrame frame = this.ring[slot(index)];
                this.chunk.writeLong(frame.index);
                this.chunk.writeLong(relative(frame.startNanos));
                this.chunk.writeLong(frame.durationNanos());
                this.chunk.writeLong(frame.gcNanos);
                this.chunk.writeBoolean(frame.isLag);
            }
            submitChunk();
        }
        this.timelineFlushedIndex = this.nextFrameIndex;
        this.lastFlushNanos = ChaosClock.nanos();
    }

    private void writeMeta(String key, String value) {
        this.chunk.writeByte(AvelProfileFormat.META);
        this.chunk.writeUTF(key);
        this.chunk.writeUTF(value);
    }

    private void writeScopes(AvelProfileScopes scopes) {
        for (int scope = 0; scope < scopes.count(); scope++) {
            this.chunk.writeByte(AvelProfileFormat.SCOPE);
            this.chunk.writeInt(scope);
            this.chunk.writeByte(scopes.kind(scope).ordinal());
            this.chunk.writeInt(scopes.parent(scope));
            this.chunk.writeUTF(scopes.label(scope).englishText());
        }
    }

    private void writeStacks(AvelStackSampler.Samples samples) {
        for (; this.writtenStackFrames < samples.frameNames().size(); this.writtenStackFrames++) {
            this.chunk.writeByte(AvelProfileFormat.STACK_FRAME);
            this.chunk.writeInt(this.writtenStackFrames);
            this.chunk.writeUTF(samples.frameNames().get(this.writtenStackFrames));
        }
        for (; this.writtenStacks < samples.stacks().size(); this.writtenStacks++) {
            int[] frames = samples.stacks().get(this.writtenStacks);
            this.chunk.writeByte(AvelProfileFormat.STACK);
            this.chunk.writeInt(this.writtenStacks);
            this.chunk.writeInt(frames.length);
            for (int frame : frames) this.chunk.writeInt(frame);
        }
    }

    private void writeFrame(AvelRecordedFrame frame) {
        this.chunk.writeByte(AvelProfileFormat.FRAME);
        this.chunk.writeLong(frame.index);
        this.chunk.writeLong(relative(frame.startNanos));
        this.chunk.writeLong(relative(frame.endNanos));
        this.chunk.writeLong(frame.gcNanos);
        this.chunk.writeLong(frame.pacedNanos);
        this.chunk.writeLong(frame.baselineNanos);
        this.chunk.writeLong(frame.thresholdNanos);
        this.chunk.writeBoolean(frame.isLag);
        this.chunk.writeBoolean(frame.hasGpu);
        this.chunk.writeInt(frame.entryCount);
        for (int i = 0; i < frame.entryCount; i++) {
            this.chunk.writeInt(frame.scopes[i]);
            this.chunk.writeLong(frame.cpuNanos[i]);
            this.chunk.writeLong(frame.gpuNanos[i]);
            this.chunk.writeInt(frame.runs[i]);
            this.chunk.writeInt(frame.draws[i]);
            this.chunk.writeInt(frame.stateChanges[i]);
        }
    }

    private void writeSamples(AvelStackSampler.Samples samples) {
        this.chunk.writeByte(AvelProfileFormat.SAMPLES);
        this.chunk.writeInt(samples.times().length);
        for (int i = 0; i < samples.times().length; i++) {
            this.chunk.writeLong(relative(samples.times()[i]));
            this.chunk.writeInt(samples.stackIds()[i]);
        }
    }

    private void submitChunk() {
        this.writer.submit(this.chunk.drain());
    }

    private long relative(long nanos) {
        return nanos - this.originNanos;
    }

    private long totalGcNanos() {
        long totalMillis = 0L;
        for (GarbageCollectorMXBean collector : this.garbageCollectors) {
            totalMillis += Math.max(0L, collector.getCollectionTime());
        }
        return totalMillis * NANOS_PER_GC_MILLI;
    }

    private static int slot(long index) {
        return (int) (index & (RING_FRAMES - 1));
    }

    private static final class Chunk {
        private ByteBuffer bytes = ByteBuffer.allocate(1 << 16);

        void write(byte[] value) {
            ensure(value.length).put(value);
        }

        void writeByte(int value) {
            ensure(Byte.BYTES).put((byte) value);
        }

        void writeBoolean(boolean value) {
            ensure(Byte.BYTES).put((byte) (value ? 1 : 0));
        }

        void writeInt(int value) {
            ensure(Integer.BYTES).putInt(value);
        }

        void writeLong(long value) {
            ensure(Long.BYTES).putLong(value);
        }

        void writeUTF(String value) {
            int start = ensure(Short.BYTES).position();
            this.bytes.putShort((short) 0);
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c >= 1 && c <= 0x7F) {
                    ensure(1).put((byte) c);
                } else if (c <= 0x7FF) {
                    ensure(2).put((byte) (0xC0 | c >> 6)).put((byte) (0x80 | c & 0x3F));
                } else {
                    ensure(3).put((byte) (0xE0 | c >> 12)).put((byte) (0x80 | c >> 6 & 0x3F)).put((byte) (0x80 | c & 0x3F));
                }
            }
            int length = this.bytes.position() - start - Short.BYTES;
            if (length > 0xFFFF) throw new IllegalArgumentException("Profile string longer than 65535 bytes");
            this.bytes.putShort(start, (short) length);
        }

        byte[] drain() {
            byte[] drained = Arrays.copyOf(this.bytes.array(), this.bytes.position());
            this.bytes.clear();
            return drained;
        }

        private ByteBuffer ensure(int count) {
            if (this.bytes.remaining() < count) {
                ByteBuffer grown = ByteBuffer.allocate(Math.max(this.bytes.capacity() * 2, this.bytes.position() + count));
                this.bytes = grown.put(this.bytes.flip());
            }
            return this.bytes;
        }
    }
}

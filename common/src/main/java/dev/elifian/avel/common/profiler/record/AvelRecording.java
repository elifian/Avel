package dev.elifian.avel.common.profiler.record;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.profiler.AvelLagDetector;
import dev.elifian.avel.common.profiler.AvelProfileFrame;
import dev.elifian.avel.common.profiler.AvelProfileScopes;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AvelRecording {
    private static final int RING_FRAMES = 2048;
    private static final long PRE_LAG_NANOS = 1_000_000_000L;
    private static final long POST_LAG_NANOS = 500_000_000L;
    private static final int GPU_SETTLE_FRAMES = 6;
    private static final long TIMELINE_FLUSH_NANOS = 1_000_000_000L;
    private static final long DISCONTINUITY_NANOS = 5_000_000_000L;
    private static final long NANOS_PER_GC_MILLI = 1_000_000L;
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final long NONE = -1L;

    private final Path file;
    private final long originNanos;
    private final AvelProfileWriter writer;
    private final AvelStackSampler sampler = new AvelStackSampler(Thread.currentThread());
    private final AvelLagDetector detector = new AvelLagDetector();
    private final AvelRecordedFrame[] ring = new AvelRecordedFrame[RING_FRAMES];
    private final List<GarbageCollectorMXBean> garbageCollectors = ManagementFactory.getGarbageCollectorMXBeans();
    private final ByteArrayOutputStream chunkBytes = new ByteArrayOutputStream(1 << 16);
    private final DataOutputStream chunk = new DataOutputStream(this.chunkBytes);
    private long nextFrameIndex;
    private long previousFrameEndNanos = NONE;
    private long previousGcNanos;
    private long timelineFlushedIndex;
    private long lastTimelineFlushNanos;
    private long pendingLagStartNanos = NONE;
    private long pendingLagEndNanos;
    private long pendingLagSettleIndex;
    private long detailedFlushedIndex;
    private long samplesFlushedNanos;
    private int writtenStackFrames;
    private int writtenStacks;
    private int lagCount;

    public AvelRecording(Path file, Map<String, String> metadata) {
        this.file = file;
        this.originNanos = System.nanoTime();
        this.lastTimelineFlushNanos = this.originNanos;
        this.samplesFlushedNanos = this.originNanos;
        for (int i = 0; i < RING_FRAMES; i++) {
            this.ring[i] = new AvelRecordedFrame();
        }
        this.previousGcNanos = totalGcNanos();
        this.writer = new AvelProfileWriter(file);
        try {
            this.chunk.write(AvelProfileFormat.MAGIC);
            this.chunk.writeInt(AvelProfileFormat.VERSION);
            for (Map.Entry<String, String> entry : metadata.entrySet()) {
                this.chunk.writeByte(AvelProfileFormat.META);
                this.chunk.writeUTF(entry.getKey());
                this.chunk.writeUTF(entry.getValue());
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        submitChunk();
    }

    public Path file() {
        return this.file;
    }

    public int lagCount() {
        return this.lagCount;
    }

    public long addFrame(AvelProfileFrame frame, int scopeCount, long frameEndNanos, long pacedFrameNanos,
            AvelProfileScopes scopes) {
        long gcNanos = totalGcNanos();
        long frameStartNanos = this.previousFrameEndNanos;
        this.previousFrameEndNanos = frameEndNanos;
        long frameGcNanos = gcNanos - this.previousGcNanos;
        this.previousGcNanos = gcNanos;
        if (frameStartNanos == NONE || frameEndNanos - frameStartNanos > DISCONTINUITY_NANOS) {
            flushPendingLag(scopes);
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
        if (recorded.isLag) {
            onLag(recorded);
        }
        if (this.pendingLagStartNanos != NONE && frameEndNanos > this.pendingLagEndNanos
                && index >= this.pendingLagSettleIndex) {
            flushPendingLag(scopes);
        }
        if (frameEndNanos - this.lastTimelineFlushNanos > TIMELINE_FLUSH_NANOS) {
            flushTimeline();
        }
        return index;
    }

    public void attachGpu(long frameIndex, long[] gpuFrameNanos) {
        if (frameIndex == NONE || frameIndex < this.nextFrameIndex - RING_FRAMES) {
            return;
        }
        AvelRecordedFrame recorded = this.ring[slot(frameIndex)];
        if (recorded.index == frameIndex) {
            recorded.attachGpu(gpuFrameNanos);
        }
    }

    public void discontinue(AvelProfileScopes scopes) {
        flushPendingLag(scopes);
        flushTimeline();
        this.previousFrameEndNanos = NONE;
        this.detailedFlushedIndex = this.nextFrameIndex;
    }

    public void close(AvelProfileScopes scopes, Runnable afterWrite) {
        this.sampler.stop();
        if (scopes != null) {
            discontinue(scopes);
        } else {
            flushTimeline();
        }
        try {
            this.chunk.writeByte(AvelProfileFormat.END);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        submitChunk();
        this.writer.close(afterWrite);
    }

    private void onLag(AvelRecordedFrame lag) {
        this.lagCount++;
        Avel.LOGGER.info(String.format(Locale.ROOT,
                "Avel lag: frame %.1f ms, typical %.1f ms (recording to %s)",
                lag.durationNanos() / NANOS_PER_MILLI, lag.baselineNanos / NANOS_PER_MILLI, this.file.getFileName()));
        if (this.pendingLagStartNanos == NONE) {
            this.pendingLagStartNanos = lag.startNanos - PRE_LAG_NANOS;
        }
        this.pendingLagEndNanos = lag.endNanos + POST_LAG_NANOS;
        this.pendingLagSettleIndex = lag.index + GPU_SETTLE_FRAMES;
    }

    private void flushPendingLag(AvelProfileScopes scopes) {
        if (this.pendingLagStartNanos == NONE) {
            return;
        }
        long firstIndex = Math.max(this.detailedFlushedIndex, Math.max(0L, this.nextFrameIndex - RING_FRAMES));
        while (firstIndex < this.nextFrameIndex && this.ring[slot(firstIndex)].endNanos < this.pendingLagStartNanos) {
            firstIndex++;
        }
        AvelStackSampler.Samples samples = this.sampler.samplesBetween(
                Math.max(this.samplesFlushedNanos, this.pendingLagStartNanos), this.previousFrameEndNanos);
        try {
            writeScopes(scopes);
            writeStacks(samples);
            for (long index = firstIndex; index < this.nextFrameIndex; index++) {
                writeFrame(this.ring[slot(index)]);
            }
            writeSamples(samples);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        submitChunk();
        this.detailedFlushedIndex = this.nextFrameIndex;
        this.samplesFlushedNanos = this.previousFrameEndNanos;
        this.pendingLagStartNanos = NONE;
    }

    private void flushTimeline() {
        long firstIndex = Math.max(this.timelineFlushedIndex, this.nextFrameIndex - RING_FRAMES);
        int count = (int) (this.nextFrameIndex - firstIndex);
        if (count > 0) {
            try {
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
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
            submitChunk();
        }
        this.timelineFlushedIndex = this.nextFrameIndex;
        this.lastTimelineFlushNanos = System.nanoTime();
    }

    private void writeScopes(AvelProfileScopes scopes) throws IOException {
        for (int scope = 0; scope < scopes.count(); scope++) {
            this.chunk.writeByte(AvelProfileFormat.SCOPE);
            this.chunk.writeInt(scope);
            this.chunk.writeByte(scopes.kind(scope).ordinal());
            this.chunk.writeInt(scopes.parent(scope));
            this.chunk.writeUTF(scopes.label(scope).englishText());
        }
    }

    private void writeStacks(AvelStackSampler.Samples samples) throws IOException {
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
            for (int frame : frames) {
                this.chunk.writeInt(frame);
            }
        }
    }

    private void writeFrame(AvelRecordedFrame frame) throws IOException {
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

    private void writeSamples(AvelStackSampler.Samples samples) throws IOException {
        this.chunk.writeByte(AvelProfileFormat.SAMPLES);
        this.chunk.writeInt(samples.times().length);
        for (int i = 0; i < samples.times().length; i++) {
            this.chunk.writeLong(relative(samples.times()[i]));
            this.chunk.writeInt(samples.stackIds()[i]);
        }
    }

    private void submitChunk() {
        this.writer.submit(this.chunkBytes.toByteArray());
        this.chunkBytes.reset();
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
}

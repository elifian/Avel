package dev.elifian.avel.common.profiler.record;

import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import java.util.zip.InflaterInputStream;

public final class AvelTraceExport {
    static final String EXTENSION = ".trace.json.gz";
    private static final int PROCESS = 1;
    private static final int FRAMES_THREAD = 1;
    private static final int CPU_THREAD = 2;
    private static final int GPU_THREAD = 3;
    private static final int SAMPLES_THREAD = 4;
    private static final double NANOS_PER_MICRO = 1_000.0;
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final long SAMPLE_GAP_NANOS = 4 * AvelStackSampler.INTERVAL_NANOS;
    private static final int NO_PARENT = AvelProfiler.NO_SCOPE;
    private static final AvelProfileKind[] KINDS = AvelProfileKind.values();

    private final Writer out;
    private final Map<String, String> metadata = new LinkedHashMap<>();
    private final List<String> scopeNames = new ArrayList<>();
    private final List<AvelProfileKind> scopeKinds = new ArrayList<>();
    private final List<Integer> scopeParents = new ArrayList<>();
    private final List<String> stackFrameNames = new ArrayList<>();
    private final List<int[]> stacks = new ArrayList<>();
    private final long[] scopeThreadEnds = new long[SAMPLES_THREAD];
    private int[] openFrames = new int[0];
    private long[] openStarts = new long[0];
    private int openDepth;
    private long lastSampleNanos = Long.MIN_VALUE;
    private long lastFrameEndNanos;
    private boolean isFirstEvent = true;

    private AvelTraceExport(Writer out) {
        this.out = out;
    }

    public static Path export(Path profile) throws IOException {
        String name = profile.getFileName().toString();
        Path trace = profile.resolveSibling(name.substring(0, name.length() - AvelProfileFormat.EXTENSION.length()) + EXTENSION);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(Files.newInputStream(profile)))); Writer out = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(trace), 1 << 16), StandardCharsets.UTF_8))) {
            new AvelTraceExport(out).convert(in);
        }
        return trace;
    }

    private void convert(DataInputStream in) throws IOException {
        byte[] magic = new byte[AvelProfileFormat.MAGIC.length];
        in.readFully(magic);
        if (!Arrays.equals(magic, AvelProfileFormat.MAGIC) || in.readInt() != AvelProfileFormat.VERSION) {
            throw new IOException("Not an Avel profile, or an unsupported version");
        }
        this.out.write("{\"displayTimeUnit\":\"ms\",\"traceEvents\":[\n");
        writeThreadNames();
        readRecords(in);
        closeSampleStacks(this.lastSampleNanos + AvelStackSampler.INTERVAL_NANOS);
        this.out.write("\n],\"metadata\":{");
        boolean isFirst = true;
        for (Map.Entry<String, String> entry : this.metadata.entrySet()) {
            this.out.write(isFirst ? "" : ",");
            this.out.write(quote(entry.getKey()) + ":" + quote(entry.getValue()));
            isFirst = false;
        }
        this.out.write("}}\n");
    }

    private void readRecords(DataInputStream in) throws IOException {
        while (true) {
            int tag;
            try {
                tag = in.readUnsignedByte();
            } catch (EOFException truncated) {
                return;
            }
            switch (tag) {
                case AvelProfileFormat.END -> {
                    return;
                }
                case AvelProfileFormat.META -> readMeta(in);
                case AvelProfileFormat.SCOPE -> readScope(in);
                case AvelProfileFormat.STACK_FRAME -> set(this.stackFrameNames, in.readInt(), in.readUTF());
                case AvelProfileFormat.STACK -> readStack(in);
                case AvelProfileFormat.TIMELINE -> readTimeline(in);
                case AvelProfileFormat.FRAME -> readFrame(in);
                case AvelProfileFormat.SAMPLES -> readSamples(in);
                default -> throw new IOException("Unknown Avel profile record " + tag);
            }
        }
    }

    private void readMeta(DataInputStream in) throws IOException {
        String key = in.readUTF();
        String value = in.readUTF();
        if (key.equals(AvelProfileFormat.PACK_KEY)) readPack(value);
        else this.metadata.put(key, value);
    }

    /** The first pack names the process; a later one marks the switch on the frames track after the frames before it. */
    private void readPack(String pack) throws IOException {
        String previous = this.metadata.get(AvelProfileFormat.PACK_KEY);
        if (previous == null) {
            this.metadata.put(AvelProfileFormat.PACK_KEY, pack);
            event("{\"name\":\"process_name\",\"ph\":\"M\",\"pid\":%d,\"args\":{\"name\":%s}}", PROCESS, quote("Avel (" + pack + ")"));
            return;
        }
        this.metadata.put(AvelProfileFormat.PACK_KEY, previous + ", then " + pack);
        event("{\"name\":%s,\"ph\":\"i\",\"s\":\"g\",\"pid\":%d,\"tid\":%d,\"ts\":%s}", quote("pack: " + pack), PROCESS, FRAMES_THREAD, micros(this.lastFrameEndNanos));
    }

    private void readScope(DataInputStream in) throws IOException {
        int id = in.readInt();
        AvelProfileKind kind = KINDS[in.readUnsignedByte()];
        int parent = in.readInt();
        String name = in.readUTF();
        set(this.scopeNames, id, name);
        set(this.scopeKinds, id, kind);
        set(this.scopeParents, id, parent);
    }

    private void readStack(DataInputStream in) throws IOException {
        int id = in.readInt();
        int[] frames = new int[in.readInt()];
        for (int i = 0; i < frames.length; i++) frames[i] = in.readInt();
        set(this.stacks, id, frames);
    }

    private void readTimeline(DataInputStream in) throws IOException {
        int count = in.readInt();
        for (int i = 0; i < count; i++) {
            in.readLong();
            long start = in.readLong();
            long duration = in.readLong();
            long gc = in.readLong();
            boolean isLag = in.readBoolean();
            long end = start + duration;
            this.lastFrameEndNanos = Math.max(this.lastFrameEndNanos, end);
            event("{\"name\":\"frame time\",\"ph\":\"C\",\"pid\":%d,\"ts\":%s,\"args\":{\"ms\":%s}}", PROCESS, micros(end), millis(duration));
            if (gc > 0) {
                event("{\"name\":\"GC pause\",\"ph\":\"C\",\"pid\":%d,\"ts\":%s,\"args\":{\"ms\":%s}}", PROCESS, micros(end), millis(gc));
            }
            if (isLag) {
                event("{\"name\":\"lag\",\"ph\":\"i\",\"s\":\"g\",\"pid\":%d,\"tid\":%d,\"ts\":%s,\"args\":{\"frame ms\":%s}}", PROCESS, FRAMES_THREAD, micros(end), millis(duration));
            }
        }
    }

    private void readFrame(DataInputStream in) throws IOException {
        long index = in.readLong();
        long start = in.readLong();
        long end = in.readLong();
        long gc = in.readLong();
        long paced = in.readLong();
        long baseline = in.readLong();
        long threshold = in.readLong();
        boolean isLag = in.readBoolean();
        boolean hasGpu = in.readBoolean();
        int count = in.readInt();
        int[] scopes = new int[count];
        long[] cpu = new long[count];
        long[] gpu = new long[count];
        int[] runs = new int[count];
        int[] draws = new int[count];
        int[] states = new int[count];
        for (int i = 0; i < count; i++) {
            scopes[i] = in.readInt();
            cpu[i] = in.readLong();
            gpu[i] = in.readLong();
            runs[i] = in.readInt();
            draws[i] = in.readInt();
            states[i] = in.readInt();
        }
        this.lastFrameEndNanos = Math.max(this.lastFrameEndNanos, end);
        event("{\"name\":%s,\"ph\":\"X\",\"pid\":%d,\"tid\":%d,\"ts\":%s,\"dur\":%s,\"args\":{\"frame\":%d,\"frame ms\":%s,\"typical ms\":%s,\"lag threshold ms\":%s,\"GC ms\":%s,\"paced ms\":%s}}", quote(isLag ? "LAG frame" : "frame"), PROCESS, FRAMES_THREAD, micros(start), micros(end - start), index, millis(end - start), millis(baseline), millis(threshold), millis(gc), millis(paced));
        FrameScopes frame = new FrameScopes(scopes, runs, draws, states);
        writeScopeTree(frame, cpu, CPU_THREAD, start);
        if (hasGpu) writeScopeTree(frame, gpu, GPU_THREAD, start);
    }

    private void writeScopeTree(FrameScopes frame, long[] durations, int thread, long frameStart) throws IOException {
        long cursor = Math.max(frameStart, this.scopeThreadEnds[thread]);
        int total = frameTotalEntry(frame);
        if (total >= 0 && durations[total] > 0) {
            cursor = writeScope(frame, durations, total, thread, cursor, cursor + durations[total]);
        } else {
            for (int i = 0; i < frame.scopes.length; i++) {
                if (parentEntry(frame, i) < 0 && durations[i] > 0) {
                    cursor = writeScope(frame, durations, i, thread, cursor, Long.MAX_VALUE);
                }
            }
        }
        this.scopeThreadEnds[thread] = cursor;
    }

    private int frameTotalEntry(FrameScopes frame) {
        for (int i = 0; i < frame.scopes.length; i++) {
            if (isFrameTotal(frame.scopes[i])) return i;
        }
        return -1;
    }

    private boolean isFrameTotal(int scope) {
        return scope < this.scopeKinds.size() && this.scopeKinds.get(scope) == AvelProfileKind.FRAME;
    }

    private long writeScope(FrameScopes frame, long[] durations, int entry, int thread, long start, long limit) throws IOException {
        long end = Math.min(limit, start + durations[entry]);
        if (end <= start) return start;
        int scope = frame.scopes[entry];
        event("{\"name\":%s,\"cat\":%s,\"ph\":\"X\",\"pid\":%d,\"tid\":%d,\"ts\":%s,\"dur\":%s,\"args\":{\"ms\":%s,\"runs\":%d,\"draws\":%d,\"state changes\":%d}}", quote(scopeName(scope)), quote(scopeKind(scope)), PROCESS, thread, micros(start), micros(end - start), millis(durations[entry]), frame.runs[entry], frame.draws[entry], frame.states[entry]);
        long cursor = start;
        boolean isFrameTotal = isFrameTotal(scope);
        for (int child = 0; child < frame.scopes.length; child++) {
            int parent = parentEntry(frame, child);
            boolean isChild = parent == entry || isFrameTotal && child != entry && parent < 0;
            if (isChild && durations[child] > 0) cursor = writeScope(frame, durations, child, thread, cursor, end);
        }
        return end;
    }

    private int parentEntry(FrameScopes frame, int entry) {
        int scope = frame.scopes[entry];
        int parent = scope < this.scopeParents.size() ? this.scopeParents.get(scope) : NO_PARENT;
        if (parent == NO_PARENT) return -1;
        for (int i = 0; i < frame.scopes.length; i++) {
            if (frame.scopes[i] == parent) return i;
        }
        return -1;
    }

    private void readSamples(DataInputStream in) throws IOException {
        int count = in.readInt();
        for (int i = 0; i < count; i++) {
            long time = in.readLong();
            int[] stack = this.stacks.get(in.readInt());
            if (time - this.lastSampleNanos > SAMPLE_GAP_NANOS) {
                closeSampleStacks(this.lastSampleNanos + AvelStackSampler.INTERVAL_NANOS);
            }
            int common = 0;
            while (common < this.openDepth && common < stack.length && this.openFrames[common] == stack[common]) {
                common++;
            }
            closeSampleStacksAbove(common, time);
            if (this.openFrames.length < stack.length) {
                this.openFrames = Arrays.copyOf(this.openFrames, stack.length);
                this.openStarts = Arrays.copyOf(this.openStarts, stack.length);
            }
            for (int depth = common; depth < stack.length; depth++) {
                this.openFrames[depth] = stack[depth];
                this.openStarts[depth] = time;
            }
            this.openDepth = stack.length;
            this.lastSampleNanos = time;
        }
    }

    private void closeSampleStacks(long end) throws IOException {
        closeSampleStacksAbove(0, end);
    }

    private void closeSampleStacksAbove(int depth, long end) throws IOException {
        for (int open = this.openDepth - 1; open >= depth; open--) {
            String name = this.stackFrameNames.get(this.openFrames[open]);
            event("{\"name\":%s,\"cat\":\"sample\",\"ph\":\"X\",\"pid\":%d,\"tid\":%d,\"ts\":%s,\"dur\":%s}", quote(name), PROCESS, SAMPLES_THREAD, micros(this.openStarts[open]), micros(end - this.openStarts[open]));
        }
        this.openDepth = Math.min(this.openDepth, depth);
    }

    private void writeThreadNames() throws IOException {
        threadName(FRAMES_THREAD, "Frames");
        threadName(CPU_THREAD, "CPU time per scope (frame totals)");
        threadName(GPU_THREAD, "GPU time per scope (frame totals)");
        threadName(SAMPLES_THREAD, "Render thread stack samples");
    }

    private void threadName(int thread, String name) throws IOException {
        event("{\"name\":\"thread_name\",\"ph\":\"M\",\"pid\":%d,\"tid\":%d,\"args\":{\"name\":%s}}", PROCESS, thread, quote(name));
        event("{\"name\":\"thread_sort_index\",\"ph\":\"M\",\"pid\":%d,\"tid\":%d,\"args\":{\"sort_index\":%d}}", PROCESS, thread, thread);
    }

    private String scopeName(int scope) {
        return scope < this.scopeNames.size() && this.scopeNames.get(scope) != null ? this.scopeNames.get(scope) : "scope " + scope;
    }

    private String scopeKind(int scope) {
        AvelProfileKind kind = scope < this.scopeKinds.size() ? this.scopeKinds.get(scope) : null;
        return kind == null ? "unknown" : kind.name().toLowerCase(Locale.ROOT);
    }

    private void event(String format, Object... args) throws IOException {
        if (!this.isFirstEvent) this.out.write(",\n");
        this.isFirstEvent = false;
        this.out.write(String.format(Locale.ROOT, format, args));
    }

    private static <T> void set(List<T> list, int index, T value) {
        while (list.size() <= index) list.add(null);
        list.set(index, value);
    }

    private static String micros(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / NANOS_PER_MICRO);
    }

    private static String millis(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / NANOS_PER_MILLI);
    }

    private static String quote(String text) {
        StringBuilder quoted = new StringBuilder(text.length() + 2).append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> quoted.append("\\\"");
                case '\\' -> quoted.append("\\\\");
                case '\n' -> quoted.append("\\n");
                default -> {
                    if (c < 0x20) quoted.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else quoted.append(c);
                }
            }
        }
        return quoted.append('"').toString();
    }

    private record FrameScopes(int[] scopes, int[] runs, int[] draws, int[] states) {
    }
}

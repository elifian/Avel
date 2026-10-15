package dev.elifian.chaoslumen.common.profiler.record;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

final class LumenStackSampler {
    static final long INTERVAL_NANOS = 2_000_000L;
    private static final int CAPACITY = 1 << 15;
    private static final int MAX_DEPTH = 256;
    private static final int UNKNOWN = -1;

    private final Thread target;
    private final Thread sampler;
    private final long[] times = new long[CAPACITY];
    private final int[] stackIds = new int[CAPACITY];
    private final Object2IntOpenHashMap<StackTraceElement> frameIdsByElement = new Object2IntOpenHashMap<>();
    private final Object2IntOpenHashMap<String> frameIdsByName = new Object2IntOpenHashMap<>();
    private final List<String> frameNames = new ArrayList<>();
    private final Object2IntOpenHashMap<Stack> stackIdsByStack = new Object2IntOpenHashMap<>();
    private final List<int[]> stacks = new ArrayList<>();
    private volatile boolean isRunning = true;
    private long count;

    LumenStackSampler(Thread target) {
        this.target = target;
        this.frameIdsByElement.defaultReturnValue(UNKNOWN);
        this.frameIdsByName.defaultReturnValue(UNKNOWN);
        this.stackIdsByStack.defaultReturnValue(UNKNOWN);
        this.sampler = new Thread(this::run, "ChaosLumen stack sampler");
        this.sampler.setDaemon(true);
        this.sampler.setPriority(Thread.MAX_PRIORITY);
        this.sampler.start();
    }

    void stop() {
        this.isRunning = false;
        LockSupport.unpark(this.sampler);
    }

    synchronized Samples samplesBetween(long fromNanos, long toNanos) {
        long first = this.count;
        while (first > 0 && first > this.count - CAPACITY && this.times[slot(first - 1)] >= fromNanos) {
            first--;
        }
        long last = first;
        while (last < this.count && this.times[slot(last)] <= toNanos) {
            last++;
        }
        int size = (int) (last - first);
        long[] sampleTimes = new long[size];
        int[] sampleStacks = new int[size];
        for (int i = 0; i < size; i++) {
            sampleTimes[i] = this.times[slot(first + i)];
            sampleStacks[i] = this.stackIds[slot(first + i)];
        }
        return new Samples(sampleTimes, sampleStacks, List.copyOf(this.stacks), List.copyOf(this.frameNames));
    }

    private void run() {
        while (this.isRunning) {
            LockSupport.parkNanos(INTERVAL_NANOS);
            StackTraceElement[] trace = this.target.getStackTrace();
            long nowNanos = System.nanoTime();
            if (trace.length > 0) {
                record(trace, nowNanos);
            }
        }
    }

    private synchronized void record(StackTraceElement[] trace, long nowNanos) {
        int depth = Math.min(trace.length, MAX_DEPTH);
        int[] frames = new int[depth];
        for (int i = 0; i < depth; i++) {
            frames[i] = frameId(trace[trace.length - 1 - i]);
        }
        Stack stack = new Stack(frames);
        int id = this.stackIdsByStack.getInt(stack);
        if (id == UNKNOWN) {
            id = this.stacks.size();
            this.stacks.add(frames);
            this.stackIdsByStack.put(stack, id);
        }
        int index = slot(this.count++);
        this.times[index] = nowNanos;
        this.stackIds[index] = id;
    }

    private int frameId(StackTraceElement element) {
        int id = this.frameIdsByElement.getInt(element);
        if (id != UNKNOWN) {
            return id;
        }
        String name = element.getClassName() + '.' + element.getMethodName();
        id = this.frameIdsByName.getInt(name);
        if (id == UNKNOWN) {
            id = this.frameNames.size();
            this.frameNames.add(name);
            this.frameIdsByName.put(name, id);
        }
        this.frameIdsByElement.put(element, id);
        return id;
    }

    private static int slot(long sample) {
        return (int) (sample & (CAPACITY - 1));
    }

    record Samples(long[] times, int[] stackIds, List<int[]> stacks, List<String> frameNames) {
    }

    private record Stack(int[] frames) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Stack stack && Arrays.equals(this.frames, stack.frames);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(this.frames);
        }
    }
}

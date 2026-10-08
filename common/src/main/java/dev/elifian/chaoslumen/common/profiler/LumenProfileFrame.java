package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCommandCounter;
import java.util.Arrays;

final class LumenProfileFrame {
    final long[] cpuNanos;
    final long[] runs;
    final long[] draws;
    final long[] stateChanges;
    private final long[] startNanos;
    private final long[] drawsAtStart;
    private final long[] stateChangesAtStart;
    private final ChaosGpuCommandCounter counter;

    LumenProfileFrame(int capacity, ChaosGpuCommandCounter counter) {
        this.cpuNanos = new long[capacity];
        this.runs = new long[capacity];
        this.draws = new long[capacity];
        this.stateChanges = new long[capacity];
        this.startNanos = new long[capacity];
        this.drawsAtStart = new long[capacity];
        this.stateChangesAtStart = new long[capacity];
        this.counter = counter;
    }

    void begin(int scope) {
        this.drawsAtStart[scope] = this.counter.submissions();
        this.stateChangesAtStart[scope] = this.counter.stateChanges();
        this.startNanos[scope] = System.nanoTime();
    }

    void end(int scope) {
        this.cpuNanos[scope] += System.nanoTime() - this.startNanos[scope];
        this.runs[scope]++;
        this.draws[scope] += this.counter.submissions() - this.drawsAtStart[scope];
        this.stateChanges[scope] += this.counter.stateChanges() - this.stateChangesAtStart[scope];
    }

    void clear(int scopeCount) {
        Arrays.fill(this.cpuNanos, 0, scopeCount, 0L);
        Arrays.fill(this.runs, 0, scopeCount, 0L);
        Arrays.fill(this.draws, 0, scopeCount, 0L);
        Arrays.fill(this.stateChanges, 0, scopeCount, 0L);
    }
}

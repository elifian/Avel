package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCommandCounter;
import java.util.Arrays;

public final class LumenProfileFrame {
    public final long[] cpuNanos;
    public final long[] runs;
    public final long[] draws;
    public final long[] stateChanges;
    private final long[] startNanos;
    private final long[] drawsAtStart;
    private final long[] stateChangesAtStart;
    private final ChaosGpuCommandCounter counter;
    private long lastCpuNanos;
    private long lastDraws;
    private long lastStateChanges;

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
        this.lastCpuNanos = System.nanoTime() - this.startNanos[scope];
        this.lastDraws = this.counter.submissions() - this.drawsAtStart[scope];
        this.lastStateChanges = this.counter.stateChanges() - this.stateChangesAtStart[scope];
        this.cpuNanos[scope] += this.lastCpuNanos;
        this.runs[scope]++;
        this.draws[scope] += this.lastDraws;
        this.stateChanges[scope] += this.lastStateChanges;
    }

    void excludeLastEnded(int scope) {
        this.cpuNanos[scope] -= this.lastCpuNanos;
        this.draws[scope] -= this.lastDraws;
        this.stateChanges[scope] -= this.lastStateChanges;
    }

    void clear(int scopeCount) {
        Arrays.fill(this.cpuNanos, 0, scopeCount, 0L);
        Arrays.fill(this.runs, 0, scopeCount, 0L);
        Arrays.fill(this.draws, 0, scopeCount, 0L);
        Arrays.fill(this.stateChanges, 0, scopeCount, 0L);
    }
}

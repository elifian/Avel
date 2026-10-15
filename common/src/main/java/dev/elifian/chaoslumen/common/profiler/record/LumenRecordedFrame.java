package dev.elifian.chaoslumen.common.profiler.record;

import dev.elifian.chaoslumen.common.profiler.LumenProfileFrame;
import java.util.Arrays;

final class LumenRecordedFrame {
    static final long NOT_MEASURED = -1L;

    long index;
    long startNanos;
    long endNanos;
    long gcNanos;
    long pacedNanos;
    long baselineNanos;
    long thresholdNanos;
    boolean isLag;
    boolean hasGpu;
    int entryCount;
    int[] scopes = new int[0];
    long[] cpuNanos = new long[0];
    long[] gpuNanos = new long[0];
    int[] runs = new int[0];
    int[] draws = new int[0];
    int[] stateChanges = new int[0];

    void capture(LumenProfileFrame frame, int scopeCount) {
        ensureCapacity(scopeCount);
        int count = 0;
        for (int scope = 0; scope < scopeCount; scope++) {
            if (frame.runs[scope] == 0L) {
                continue;
            }
            this.scopes[count] = scope;
            this.cpuNanos[count] = frame.cpuNanos[scope];
            this.gpuNanos[count] = NOT_MEASURED;
            this.runs[count] = (int) frame.runs[scope];
            this.draws[count] = (int) frame.draws[scope];
            this.stateChanges[count] = (int) frame.stateChanges[scope];
            count++;
        }
        this.entryCount = count;
        this.hasGpu = false;
    }

    void attachGpu(long[] gpuFrameNanos) {
        for (int i = 0; i < this.entryCount; i++) {
            int scope = this.scopes[i];
            if (scope < gpuFrameNanos.length) {
                this.gpuNanos[i] = gpuFrameNanos[scope];
            }
        }
        this.hasGpu = true;
    }

    long durationNanos() {
        return this.endNanos - this.startNanos;
    }

    private void ensureCapacity(int capacity) {
        if (this.scopes.length >= capacity) {
            return;
        }
        this.scopes = Arrays.copyOf(this.scopes, capacity);
        this.cpuNanos = Arrays.copyOf(this.cpuNanos, capacity);
        this.gpuNanos = Arrays.copyOf(this.gpuNanos, capacity);
        this.runs = Arrays.copyOf(this.runs, capacity);
        this.draws = Arrays.copyOf(this.draws, capacity);
        this.stateChanges = Arrays.copyOf(this.stateChanges, capacity);
    }
}

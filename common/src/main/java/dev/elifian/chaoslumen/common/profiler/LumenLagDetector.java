package dev.elifian.chaoslumen.common.profiler;

import java.util.Arrays;

public final class LumenLagDetector {
    private static final int WINDOW_FRAMES = 120;
    private static final int WARMUP_FRAMES = 30;
    private static final long LAG_FACTOR = 2L;
    private static final long MIN_LAG_EXCESS_NANOS = 8_000_000L;
    private static final double PACING_TOLERANCE = 1.25;

    private final long[] recentFrameNanos = new long[WINDOW_FRAMES];
    private final long[] sortedFrameNanos = new long[WINDOW_FRAMES];
    private int recentCount;
    private int nextSlot;
    private long baselineNanos;

    public long baselineNanos() {
        return this.baselineNanos;
    }

    public long thresholdNanos() {
        return Math.max(this.baselineNanos * LAG_FACTOR, this.baselineNanos + MIN_LAG_EXCESS_NANOS);
    }

    public boolean inspect(long frameNanos, long pacedFrameNanos) {
        boolean isLag = this.recentCount >= WARMUP_FRAMES && frameNanos > thresholdNanos()
                && frameNanos > pacedFrameNanos * PACING_TOLERANCE;
        this.recentFrameNanos[this.nextSlot] = frameNanos;
        this.nextSlot = (this.nextSlot + 1) % WINDOW_FRAMES;
        this.recentCount = Math.min(this.recentCount + 1, WINDOW_FRAMES);
        System.arraycopy(this.recentFrameNanos, 0, this.sortedFrameNanos, 0, this.recentCount);
        Arrays.sort(this.sortedFrameNanos, 0, this.recentCount);
        this.baselineNanos = this.sortedFrameNanos[this.recentCount / 2];
        return isLag;
    }
}

package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.config.AvelConfig;
import java.util.concurrent.TimeUnit;

/**
 * Picks the render scale between {@link AvelConfig#MIN_RENDER_SCALE} and the configured one from the measured frame time.
 * Every change reallocates the pack's targets, so it moves in steps, at most once per window, and raises back up with a growing delay after a drop that followed a raise.
 */
public final class AvelAdaptiveResolution {
    private static final float STEP = 0.05F;
    private static final float MISS_TOLERANCE = 1.08F;
    private static final float MET_TOLERANCE = 1.03F;
    private static final float USEFUL_DROP_GAIN = 0.97F;
    private static final long WINDOW_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
    private static final long HITCH_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    private static final long FIRST_RAISE_DELAY_NANOS = TimeUnit.SECONDS.toNanos(3);
    private static final long MAX_RAISE_DELAY_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final long USELESS_DROP_LOCK_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static final float UNSET = 0.0F;

    private float scale = UNSET;
    private long lastFrameNanos;
    private long windowStartNanos;
    private long windowSumNanos;
    private int windowFrames;
    private long raiseDelayNanos = FIRST_RAISE_DELAY_NANOS;
    private long nextRaiseNanos;
    private long lastRaiseNanos;
    private long lastDropNanos;
    private long dropsLockedUntilNanos;
    private float scaleBeforeDrop = UNSET;
    private long frameNanosBeforeDrop;

    /** {@code targetFrameNanos} is the frame time to hold, 0 when unknown. */
    public float update(float maxScale, long targetFrameNanos, long nowNanos) {
        long frameNanos = nowNanos - this.lastFrameNanos;
        this.lastFrameNanos = nowNanos;
        if (targetFrameNanos <= 0) {
            reset();
            return maxScale;
        }
        if (this.scale == UNSET || this.scale > maxScale) this.scale = maxScale;
        if (this.windowFrames == 0 && this.windowStartNanos == 0) this.windowStartNanos = nowNanos;
        if (frameNanos < HITCH_NANOS) {
            this.windowSumNanos += frameNanos;
            this.windowFrames++;
        }
        if (nowNanos - this.windowStartNanos >= WINDOW_NANOS) {
            if (this.windowFrames > 0) {
                evaluate(this.windowSumNanos / this.windowFrames, targetFrameNanos, maxScale, nowNanos);
            }
            this.windowStartNanos = nowNanos;
            this.windowSumNanos = 0;
            this.windowFrames = 0;
        }
        return this.scale;
    }

    private void reset() {
        this.scale = UNSET;
        this.windowStartNanos = 0;
        this.windowSumNanos = 0;
        this.windowFrames = 0;
        this.scaleBeforeDrop = UNSET;
    }

    private void evaluate(long averageNanos, long targetNanos, float maxScale, long nowNanos) {
        if (this.scaleBeforeDrop != UNSET) {
            float scaleBefore = this.scaleBeforeDrop;
            boolean helped = averageNanos < this.frameNanosBeforeDrop * USEFUL_DROP_GAIN;
            this.scaleBeforeDrop = UNSET;
            if (!helped) {
                this.scale = scaleBefore;
                this.dropsLockedUntilNanos = nowNanos + USELESS_DROP_LOCK_NANOS;
                return;
            }
        }
        if (averageNanos > targetNanos * MISS_TOLERANCE) {
            if (nowNanos >= this.dropsLockedUntilNanos) drop(averageNanos, targetNanos, nowNanos);
        } else if (averageNanos < targetNanos * MET_TOLERANCE && this.scale < maxScale && nowNanos >= this.nextRaiseNanos) {
            raise(maxScale, nowNanos);
        }
    }

    private void drop(long averageNanos, long targetNanos, long nowNanos) {
        float wanted = this.scale * (float) Math.sqrt((double) targetNanos / averageNanos);
        float lowered = (float) Math.floor(Math.min(this.scale - STEP, wanted) / STEP) * STEP;
        float next = Math.max(AvelConfig.MIN_RENDER_SCALE, lowered);
        if (next >= this.scale) return;
        if (this.lastRaiseNanos != 0 && nowNanos - this.lastRaiseNanos < this.raiseDelayNanos) {
            this.raiseDelayNanos = Math.min(this.raiseDelayNanos * 2, MAX_RAISE_DELAY_NANOS);
        }
        this.scaleBeforeDrop = this.scale;
        this.frameNanosBeforeDrop = averageNanos;
        this.scale = next;
        this.lastDropNanos = nowNanos;
        this.nextRaiseNanos = nowNanos + this.raiseDelayNanos;
    }

    private void raise(float maxScale, long nowNanos) {
        if (nowNanos - this.lastDropNanos > MAX_RAISE_DELAY_NANOS) this.raiseDelayNanos = FIRST_RAISE_DELAY_NANOS;
        this.scale = Math.min(maxScale, this.scale + STEP);
        this.lastRaiseNanos = nowNanos;
        this.nextRaiseNanos = nowNanos + this.raiseDelayNanos;
    }
}

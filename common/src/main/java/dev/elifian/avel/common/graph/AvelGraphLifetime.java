package dev.elifian.avel.common.graph;

/**
 * How long a live edit lasts and how it fades, in milliseconds.
 *
 * @param durationMillis time from start to end, fade-out included; 0 for an edit that lasts until released
 * @param fadeInMillis time to reach full weight after start
 * @param fadeOutMillis time from full weight to zero before the end, or after a release
 */
public record AvelGraphLifetime(long durationMillis, long fadeInMillis, long fadeOutMillis) {
    public static final AvelGraphLifetime PERMANENT = new AvelGraphLifetime(0, 0, 0);

    /** End time of an edit started at start; releasedAt is ignored unless isReleased. */
    public long end(long start, boolean isReleased, long releasedAt) {
        long end = this.durationMillis > 0 ? start + this.durationMillis : Long.MAX_VALUE;
        return isReleased ? Math.min(end, releasedAt + this.fadeOutMillis) : end;
    }

    /** Weight in [0, 1] at now; 0 once the edit has ended. */
    public float weight(long start, boolean isReleased, long releasedAt, long now) {
        long end = end(start, isReleased, releasedAt);
        if (now >= end) return 0.0f;
        float fadeIn = this.fadeInMillis <= 0 ? 1.0f : Math.min(1.0f, Math.max(0L, now - start) / (float) this.fadeInMillis);
        float fadeOut = this.fadeOutMillis <= 0 || end == Long.MAX_VALUE ? 1.0f : Math.min(1.0f, (end - now) / (float) this.fadeOutMillis);
        return Math.min(fadeIn, fadeOut);
    }
}

package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.time.Duration;
import java.util.Objects;

/**
 * Owner, precedence, and lifetime of an override. Higher priority wins, the newest value breaks ties, and numeric
 * values blend by fade weight while discrete values switch at nonzero weight.
 *
 * @param owner stable mod id or caller key
 * @param priority precedence among owners
 * @param durationMillis total lifetime including fade-out, or zero until cleared
 * @param fadeInMillis fade-in time
 * @param fadeOutMillis fade-out time
 */
@ChaosApi.Since("0.1.0")
public record LumenOverride(String owner, int priority, long durationMillis, long fadeInMillis, long fadeOutMillis) {
    private static final long PERMANENT = 0L;
    private static final long IMMEDIATE = 0L;
    private static final int DEFAULT_PRIORITY = 0;

    public LumenOverride {
        Objects.requireNonNull(owner, "owner");
        if (owner.isEmpty()) {
            throw new IllegalArgumentException("Override owner must not be empty");
        }
        if (durationMillis < 0 || fadeInMillis < 0 || fadeOutMillis < 0) {
            throw new IllegalArgumentException("Override times must not be negative");
        }
    }

    /** Permanent override of owner at priority 0 without fades. */
    public static LumenOverride of(String owner) {
        return new LumenOverride(owner, DEFAULT_PRIORITY, PERMANENT, IMMEDIATE, IMMEDIATE);
    }

    /** Same override with another priority. */
    public LumenOverride withPriority(int priority) {
        return new LumenOverride(this.owner, priority, this.durationMillis, this.fadeInMillis, this.fadeOutMillis);
    }

    /** Same override, removed automatically after duration (fade-out included); zero = permanent. */
    public LumenOverride lasting(Duration duration) {
        return new LumenOverride(this.owner, this.priority, duration.toMillis(), this.fadeInMillis, this.fadeOutMillis);
    }

    /** Same override with fade-in and fade-out times. */
    public LumenOverride fading(Duration in, Duration out) {
        return new LumenOverride(this.owner, this.priority, this.durationMillis, in.toMillis(), out.toMillis());
    }

    public boolean isPermanent() {
        return this.durationMillis == PERMANENT;
    }
}

package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslumen.common.api.LumenApi;
import java.time.Duration;
import java.util.Objects;

/**
 * Identity, precedence and lifetime of one override set through {@link LumenSceneControl}, {@link LumenElementControl}
 * or {@link LumenProgramControl}.
 *
 * <p><b>Precedence.</b> Overrides are keyed by {@link #owner()} and target (a scene value, an element, a program, a pass
 * id). Among the overrides of one target the one with the highest {@link #priority()} wins; on equal priority the most
 * recently set one wins. Setting the same target again with the same owner replaces that owner's previous override and
 * restarts its lifetime. Clearing an owner's override reveals the next one below it, down to the pack/vanilla value.</p>
 *
 * <p><b>Lifetime.</b> A {@linkplain #isPermanent() permanent} override ({@code durationMillis == 0}) stays until it is
 * cleared; a timed one is removed automatically {@link #durationMillis()} after it was set (a scheduled event such as a
 * blood moon). Time is the client's real time, so it keeps running while the game is paused.</p>
 *
 * <p><b>Fades.</b> Every override carries a weight that rises from 0 to 1 during {@link #fadeInMillis()} after it was
 * set and falls back to 0 during {@link #fadeOutMillis()} before its duration ends or after it was cleared (a cleared
 * override with a fade-out keeps its place in the stack until the fade has finished). Numeric scene values (float and
 * vec3) are blended linearly between the value below the override and the override's value by that weight. Discrete
 * targets (bool/int scene values, textures, element modes, program toggles, passes) apply for the whole time the
 * weight is above 0; mod renderers and passes receive the weight to fade their own output.</p>
 *
 * @param owner          mod id or another stable key of the caller; all overrides of an owner can be cleared at once
 *                       with {@link LumenApi#clearOverrides(String)}
 * @param priority       precedence among owners, higher wins
 * @param durationMillis lifetime in milliseconds including the fade-out, {@code 0} = permanent
 * @param fadeInMillis   fade-in time in milliseconds, {@code 0} = immediate
 * @param fadeOutMillis  fade-out time in milliseconds, {@code 0} = immediate
 */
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

    /** Permanent override of {@code owner} at priority 0 without fades. */
    public static LumenOverride of(String owner) {
        return new LumenOverride(owner, DEFAULT_PRIORITY, PERMANENT, IMMEDIATE, IMMEDIATE);
    }

    /** Same override with another priority. */
    public LumenOverride withPriority(int priority) {
        return new LumenOverride(this.owner, priority, this.durationMillis, this.fadeInMillis, this.fadeOutMillis);
    }

    /** Same override, removed automatically after {@code duration} (fade-out included); zero = permanent. */
    public LumenOverride lasting(Duration duration) {
        return new LumenOverride(this.owner, this.priority, duration.toMillis(), this.fadeInMillis, this.fadeOutMillis);
    }

    /** Same override with fade-in and fade-out times. */
    public LumenOverride fading(Duration in, Duration out) {
        return new LumenOverride(this.owner, this.priority, this.durationMillis, in.toMillis(), out.toMillis());
    }

    /** Whether the override stays until it is cleared. */
    public boolean isPermanent() {
        return this.durationMillis == PERMANENT;
    }
}

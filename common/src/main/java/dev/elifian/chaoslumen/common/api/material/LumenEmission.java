package dev.elifian.chaoslumen.common.api.material;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * How strongly a surface lights itself. Emissive surfaces keep their texture colour regardless of the pack's
 * lighting and feed the pack's bloom through the G-buffer emission channel (or brighten the lit colour on packs
 * without one).
 *
 * @param strength            0 (not emissive) to 1 (fully self-lit)
 * @param brightnessThreshold only texels whose brightest colour channel reaches this value glow; 0 makes the whole
 *                            surface glow, higher values give "glowing eyes / runes" masks from the texture itself
 */
@ChaosApi.Since("0.1.0")
public record LumenEmission(float strength, float brightnessThreshold) {
    /** Not emissive; assigning it removes an emission set before. */
    public static final LumenEmission NONE = new LumenEmission(0.0f, 0.0f);

    public LumenEmission {
        if (!(strength >= 0.0f && strength <= 1.0f)) {
            throw new IllegalArgumentException("strength must be in 0..1, was " + strength);
        }
        if (!(brightnessThreshold >= 0.0f && brightnessThreshold <= 1.0f)) {
            throw new IllegalArgumentException("brightnessThreshold must be in 0..1, was " + brightnessThreshold);
        }
    }

    /** The whole surface glows with strength. */
    public static LumenEmission uniform(float strength) {
        return new LumenEmission(strength, 0.0f);
    }

    /** Only texels at least as bright as brightnessThreshold glow with strength. */
    public static LumenEmission brightTexels(float strength, float brightnessThreshold) {
        return new LumenEmission(strength, brightnessThreshold);
    }

    /** Whether this emission lights anything. */
    public boolean isEmissive() {
        return this.strength > 0.0f;
    }
}

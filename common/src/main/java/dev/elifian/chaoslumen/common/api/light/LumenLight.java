package dev.elifian.chaoslumen.common.api.light;

import java.util.Objects;
import net.minecraft.world.phys.Vec3;

/**
 * A dynamic point light: brightens block light around {@link #position} like a held torch, without remeshing chunks,
 * and tints it with {@link #color} where the pack or ChaosLib coloured light uses block-light colour.
 *
 * @param position  world position, or the offset from the owner entity's position for
 *                  {@link LumenLights#attach attached} lights
 * @param color     {@code 0xRRGGBB} light colour
 * @param radius    distance in blocks at which the light fades to nothing
 * @param intensity 0 to 1, the block light level reached at the centre as a fraction of the brightest level (15)
 */
public record LumenLight(Vec3 position, int color, float radius, float intensity) {
    /** White light. */
    public static final int WHITE = 0xFFFFFF;
    private static final int RGB_MASK = 0xFFFFFF;

    public LumenLight {
        Objects.requireNonNull(position, "position");
        if (!(radius > 0.0f)) {
            throw new IllegalArgumentException("radius must be positive, was " + radius);
        }
        if (!(intensity >= 0.0f && intensity <= 1.0f)) {
            throw new IllegalArgumentException("intensity must be in 0..1, was " + intensity);
        }
        color &= RGB_MASK;
    }

    /** A light as bright as a block emitting {@code lightLevel} (0 to 15), reaching as far as vanilla light would. */
    public static LumenLight ofLevel(Vec3 position, int color, int lightLevel) {
        float level = Math.max(0, Math.min(LumenLights.MAX_LIGHT_LEVEL, lightLevel));
        return new LumenLight(position, color, Math.max(level, 1.0f), level / LumenLights.MAX_LIGHT_LEVEL);
    }

    /** Copy at {@code position}. */
    public LumenLight at(Vec3 position) {
        return new LumenLight(position, this.color, this.radius, this.intensity);
    }
}

package dev.elifian.avel.common.api.light;

import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.world.phys.Vec3;

/**
 * A dynamic light that brightens block light around position() without remeshing chunks and tints it with
 * color() where coloured block light is supported.
 *
 * @param position  world position, or the offset from the owner entity's position for
 *                  attached lights
 * @param color     0xRRGGBB light colour
 * @param radius    distance in blocks at which the light fades to nothing
 * @param intensity 0 to 1, the block light level reached at the centre as a fraction of the brightest level (15)
 * @param shape     point, cone or box the light shines from
 * @param occluded  blocks stop the light where a propagated block light volume is available (ChaosLib coloured
 *                  light); without one it shines through them like any dynamic light
 */
@ChaosApi.Since("0.1.0")
public record AvelLight(Vec3 position, int color, float radius, float intensity, AvelLightShape shape,
        boolean occluded) {
    public static final int WHITE = 0xFFFFFF;
    private static final int RGB_MASK = 0xFFFFFF;

    public AvelLight {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(shape, "shape");
        if (!(radius > 0.0f)) {
            throw new IllegalArgumentException("radius must be positive, was " + radius);
        }
        if (!(intensity >= 0.0f && intensity <= 1.0f)) {
            throw new IllegalArgumentException("intensity must be in 0..1, was " + intensity);
        }
        color &= RGB_MASK;
    }

    /** A light that shines through blocks. */
    public AvelLight(Vec3 position, int color, float radius, float intensity, AvelLightShape shape) {
        this(position, color, radius, intensity, shape, false);
    }

    /** A point light. */
    public AvelLight(Vec3 position, int color, float radius, float intensity) {
        this(position, color, radius, intensity, AvelLightShape.POINT);
    }

    /** A point light as bright as a block emitting lightLevel (0 to 15), reaching as far as vanilla light would. */
    public static AvelLight ofLevel(Vec3 position, int color, int lightLevel) {
        float level = Math.max(0, Math.min(AvelLights.MAX_LIGHT_LEVEL, lightLevel));
        return new AvelLight(position, color, Math.max(level, 1.0f), level / AvelLights.MAX_LIGHT_LEVEL);
    }

    /** Copy at position. */
    public AvelLight at(Vec3 position) {
        return new AvelLight(position, this.color, this.radius, this.intensity, this.shape, this.occluded);
    }

    /** Copy shining from shape. */
    public AvelLight shaped(AvelLightShape shape) {
        return new AvelLight(this.position, this.color, this.radius, this.intensity, shape, this.occluded);
    }

    /** Copy that blocks stop, or not. */
    public AvelLight occluded(boolean occluded) {
        return new AvelLight(this.position, this.color, this.radius, this.intensity, this.shape, occluded);
    }
}

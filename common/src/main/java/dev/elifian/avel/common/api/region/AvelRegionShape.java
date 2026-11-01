package dev.elifian.avel.common.api.region;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3fc;

/**
 * The part of a region window the second world is shown in; the rest of the window keeps the main world.
 * The shape lives on a flat surface with coordinates (u, v) in 0..1.
 *
 * @param screenToSurface maps (x, y, 1) with x and y the normalized device coordinates of the main view (-1..1, origin
 *                        at the center) to homogeneous (u, v, 1) surface coordinates; divide by the third component
 * @param isOval          the ellipse inscribed in the unit square instead of the whole square
 * @param mask            optional texture, one texel per surface pixel with the top row at v = 1, kept where its red channel is at least one half
 * @param flipsMask       reads the mask mirrored along u
 */
@ChaosApi.Since("0.1.0")
public record AvelRegionShape(Matrix3fc screenToSurface, boolean isOval, @Nullable ResourceLocation mask, boolean flipsMask) {
    public AvelRegionShape {
        Objects.requireNonNull(screenToSurface, "screenToSurface");
    }
}

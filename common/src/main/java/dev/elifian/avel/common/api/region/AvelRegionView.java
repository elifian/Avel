package dev.elifian.avel.common.api.region;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.Objects;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;

/**
 * A second world shown in a window of the main frame.
 *
 * @param level      world drawn in the window; its dimension, time, weather, sky and fog feed the window's uniforms
 * @param camera     camera of that world
 * @param modelView  view matrix the nested pass renders with
 * @param projection projection the nested pass renders with, oblique near plane included, built for the aspect
 *                   width / height; Avel maps it into the window
 * @param partialTick partial tick of the nested pass
 * @param x          left edge of the window in framebuffer pixels, origin at the bottom left
 * @param y          bottom edge of the window in framebuffer pixels
 * @param width      window width in framebuffer pixels
 * @param height     window height in framebuffer pixels
 * @param shape      part of the window the second world fills, or null for the whole window
 */
@ChaosApi.Since("0.1.0")
public record AvelRegionView(ClientLevel level, Camera camera, Matrix4fc modelView, Matrix4fc projection, float partialTick, int x, int y, int width, int height, @Nullable AvelRegionShape shape) {
    public AvelRegionView {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(modelView, "modelView");
        Objects.requireNonNull(projection, "projection");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Region size must be positive: " + width + "x" + height);
        }
    }
}

package dev.elifian.chaoslumen.common.api.view;

import java.util.Objects;
import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.world.phys.Vec3;

/**
 * Where an extra view looks from for one frame.
 *
 * @param position absolute level position of the eye
 * @param yRot     yaw in degrees, like Entity#getYRot
 * @param xRot     pitch in degrees, like Entity#getXRot
 * @param roll     rotation of the image around the view direction in degrees
 * @param fov      vertical field of view in degrees
 */
@ChaosApi.Since("0.1.0")
public record LumenViewCamera(Vec3 position, float yRot, float xRot, float roll, float fov) {
    private static final float MIN_FOV = 1.0f;
    private static final float MAX_FOV = 179.0f;

    public LumenViewCamera {
        Objects.requireNonNull(position, "position");
        if (!(fov >= MIN_FOV && fov <= MAX_FOV)) {
            throw new IllegalArgumentException("View fov must be within 1..179 degrees: " + fov);
        }
    }
}

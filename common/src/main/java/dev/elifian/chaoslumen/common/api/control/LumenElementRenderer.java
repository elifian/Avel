package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.Camera;
import org.joml.Matrix4fc;

/**
 * Draws one sky or weather element in MOD mode. Unshaded sky output uses premultiplied alpha; additive draws must
 * preserve destination alpha and restore vanilla blending before returning.
 */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface LumenElementRenderer {
    void render(Context context);

    interface Context {
        LumenSkyElement element();

        /** Fade weight from zero to one. Multiply it into the renderer's alpha. */
        float weight();

        /** Fraction of the current tick, for interpolating positions and the time of day. */
        float partialTick();

        Camera camera();

        /** Camera rotation without translation: sky geometry is drawn around the eye like vanilla's. */
        Matrix4fc modelView();

        Matrix4fc projection();

        /** Tilt of the sun and moon path around the Z axis in degrees, applied after the celestial yaw. */
        float sunPathRotation();

        /** True when draws use the pack program; false when they keep vanilla shading. */
        boolean isPackShaded();
    }
}

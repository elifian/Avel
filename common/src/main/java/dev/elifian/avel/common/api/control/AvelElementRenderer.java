package dev.elifian.avel.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.Camera;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.commands.RenderPass;
//#endif

//#if MC >= 26.3
//$$ /**
 //$$ * Draws one sky or weather element in MOD mode. Unshaded sky output uses premultiplied alpha; additive pipelines must
 //$$ * not write destination alpha.
 //$$ */
//#else
/**
 * Draws one sky or weather element in MOD mode. Unshaded sky output uses premultiplied alpha; additive draws must
 * preserve destination alpha and restore vanilla blending before returning.
 */
//#endif
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface AvelElementRenderer {
    void render(Context context);

    interface Context {
        AvelSkyElement element();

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

        /** Width in pixels of the frame the element is drawn into. */
        int width();

        /** Height in pixels of the frame the element is drawn into. */
        int height();

        /** True when draws use the pack program; false when they keep vanilla shading. */
        boolean isPackShaded();

//#if MC >= 26.3
        //$$ /** Open pass of the element with default uniforms bound; Avel routes its draws to the pack's targets. */
        //$$ @ChaosApi.Since("0.1.0")
        //$$ RenderPass renderPass();
//#endif
    }

//#if MC >= 26.3
    //$$ /** Runs once per frame before any world pass opens, for offscreen GPU work; {@link Context#renderPass()} is null here. */
    //$$ @ChaosApi.Since("0.1.0")
    //$$ default void prepare(Context context) {
    //$$ }
//#endif
}

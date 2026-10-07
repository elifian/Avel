package dev.elifian.chaoslumen.common.api.control;

import net.minecraft.client.Camera;
import org.joml.Matrix4fc;

/**
 * Mod drawing of a {@link LumenSkyElement} in {@link LumenElementMode#MOD} mode, registered through
 * {@link LumenElementControl#setRenderer}. Called on the render thread at the point of the frame where vanilla would
 * draw the element, with vanilla's render state for it (the sky section for sky elements, after the pack's final pass
 * for unshaded clouds/weather). Draw with ordinary vanilla code ({@code RenderSystem}, {@code BufferBuilder},
 * {@code ShaderInstance}); ChaosLumen routes the draws:
 * <ul>
 *   <li>pack-shaded: draws go through the pack program of the element (for example a moon quad drawn with the
 *       {@code position_tex} shader becomes a {@code gbuffers_skytextured} draw with {@code renderStage == MOON}), so
 *       the pack lights, fogs and tonemaps it like vanilla's own sprite;</li>
 *   <li>unshaded: draws keep their vanilla shader and land in the sky override buffer (sky elements) or on the final
 *       image (clouds, weather), untouched by the pack.</li>
 * </ul>
 *
 * <p>The sky override buffer starts transparent black each frame and is laid over the pack's sky as premultiplied
 * colour: {@code result = buffer.rgb + (1 - buffer.a) * packSky}. Alpha a renderer writes hides the pack's sky behind
 * it (a black disc drawn with {@code defaultBlendFunc} and alpha 1 covers the pack's sun); colour drawn while the
 * buffer's alpha stays 0 is added to the pack's sky. Additive glows therefore keep the destination alpha, for example
 * with {@code RenderSystem.colorMask(true, true, true, false)} or {@code blendFuncSeparate(SRC_ALPHA, ONE, ZERO, ONE)};
 * ChaosLumen masks alpha writes while vanilla's own sun, moon and stars draw into the buffer. Vanilla keeps drawing
 * the following sky elements with its own state, so a renderer that changes the blend function sets vanilla's back
 * (sky sprites: {@code blendFuncSeparate(SRC_ALPHA, ONE, ONE, ZERO)}).</p>
 */
@FunctionalInterface
public interface LumenElementRenderer {
    /** Draws the element for the current frame. */
    void render(Context context);

    /** Frame state handed to a {@link LumenElementRenderer}. */
    interface Context {
        /** Element being drawn. */
        LumenSkyElement element();

        /** Override weight 0..1 (see {@link LumenOverride}); multiply it into the drawing's alpha to fade. */
        float weight();

        /** Fraction of the current tick, for interpolating positions and the time of day. */
        float partialTick();

        /** Camera of the frame. */
        Camera camera();

        /** Camera rotation without translation: sky geometry is drawn around the eye like vanilla's. */
        Matrix4fc modelView();

        /** Projection matrix of the frame. */
        Matrix4fc projection();

        /** Whether draws are routed through the pack's program ({@code true}) or stay vanilla. */
        boolean isPackShaded();
    }
}

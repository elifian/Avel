package dev.elifian.avel.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif
import dev.elifian.avel.common.api.control.AvelElementControl;
import dev.elifian.avel.common.api.control.AvelOverride;

/**
 * Pack targets exposed to a callback for the current frame. Colour targets are double-buffered; call flip() after
 * writing the alternate texture.
 */
@ChaosApi.Since("0.1.0")
public interface AvelPassContext {
    String pass();

    AvelStage stage();

    /** Weight 0..1 of the override that inserted the pass (see AvelOverride). */
    float weight();

    /** Internal render width of the screen-sized targets, in pixels. */
    int width();

    /** Internal render height of the screen-sized targets, in pixels. */
    int height();

    /** Current read texture of colortex<index> (0..15). */
    int colorTexture(int index);

    /** Write texture of colortex<index>; .flip it after writing. */
    int colorWriteTexture(int index);

    /** Swaps read and write texture of colortex<index>. */
    void flip(int index);

//#if MC >= 26.3
    //$$ /** depthtex<index> (0..2). */
    //$$ ChaosGpuTexture depthTexture(int index);
//#else
    /** depthtex<index> (0..2). */
    int depthTexture(int index);
//#endif

    /** Sky override buffer (premultiplied RGBA, see AvelElementControl); 0 when unused this frame. */
    int skyOverrideTexture();

    /**
     * Framebuffer whose colour attachment i is the current read texture of colortex<indices[i]>, with
     * depthtex0 attached when depth; the viewport covers it. The framebuffer is not bound.
     */
    int framebuffer(boolean depth, int... indices);
}

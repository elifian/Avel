package dev.elifian.avel.common.api.view;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.resources.ResourceLocation;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

/** An extra camera rendering the level into a texture; created by AvelViews.create. */
@ChaosApi.Since("0.1.0")
public interface AvelView {
    /**
     * Texture holding the last rendered image, registered with the texture manager: bind it like any texture
     * (GUI blits, RenderType.entityCutout(texture()) for in-world screens).
     */
    ResourceLocation texture();

//#if MC >= 26.3
    //$$ /** GPU texture behind .texture(); changes when the view is resized. */
    //$$ ChaosGpuTexture colorTexture();
//#else
    /** GL id of .texture(); changes when the view is resized. */
    int textureId();
//#endif

    /** Image width in pixels. */
    int width();

    /** Image height in pixels. */
    int height();

    /** Changes the image size; the next render uses it. */
    void resize(int width, int height);

    /** Renders every frames-th frame (1 = every frame, the default). */
    void setInterval(int frames);

    /** Pauses (false) or resumes rendering; a paused view keeps its last image. */
    void setActive(boolean isActive);

    boolean hasImage();

    /** Releases the view and its texture; calling it again does nothing. */
    void close();

    boolean isClosed();
}

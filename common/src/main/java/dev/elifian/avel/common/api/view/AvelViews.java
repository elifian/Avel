package dev.elifian.avel.common.api.view;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Renders extra cameras into textures before the main frame. Views share pack history and loaded chunks with the
 * player, and each update costs a full level render.
 */
@ChaosApi.Since("0.1.0")
public interface AvelViews {
    /** Views that can render in one frame; further due views wait for the next frames. */
    int MAX_VIEWS_PER_FRAME = 4;

    AvelView create(String owner, int width, int height, AvelViewCameraSource camera);

    void clear(String owner);

    /** Whether a view is being rendered right now (for mod renderers that should skip extra views). */
    boolean isRenderingView();
}

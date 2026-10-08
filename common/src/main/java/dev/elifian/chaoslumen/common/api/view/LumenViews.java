package dev.elifian.chaoslumen.common.api.view;

/**
 * Extra cameras rendering the level into textures: security cameras, portals, mirrors, scopes, minimaps.
 *
 * <p>Each due view renders a full level frame before the main frame (vanilla or the active pack with all its passes,
 * shadows included) from its own camera, without hands, block outline, screen overlays, view bobbing or the mod
 * post-effect stack ({@link #isRenderingView()} is {@code true} meanwhile). The frame is rendered at the window size
 * with the view's aspect ratio and scaled into the view's texture, so packs need no second set of buffers. Previous
 * matrices and camera position are kept per view, so motion-based pack effects stay correct in both; buffers a pack
 * keeps between frames (temporal accumulation) are shared with the main view. Views see the chunks loaded around the
 * player. Every view costs a level render: keep intervals high. Render thread only.</p>
 */
public interface LumenViews {
    /** Views that can render in one frame; further due views wait for the next frames. */
    int MAX_VIEWS_PER_FRAME = 4;

    /** Creates an active view of {@code width} x {@code height} pixels owned by {@code owner}. */
    LumenView create(String owner, int width, int height, LumenViewCameraSource camera);

    /** Closes every view of {@code owner}. */
    void clear(String owner);

    /** Whether a view is being rendered right now (for mod renderers that should skip extra views). */
    boolean isRenderingView();
}

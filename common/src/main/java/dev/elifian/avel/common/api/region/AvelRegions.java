package dev.elifian.avel.common.api.region;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Draws a second world into a window of the main frame through the one pack pipeline. The window's geometry lands in
 * the main G-buffer, is lit by the deferred and composite passes with the second world's own camera, dimension, sky
 * and fog uniforms, and goes through bloom, tonemap and upscaling once with the rest of the frame. No second target
 * set, history or post chain exists.
 *
 * Limits: the window uses the programs of the main frame's dimension, the main world's shadow map is replaced by an
 * empty one inside it (no shadows), and translucent geometry of the second world is lit like opaque geometry.
 * Prepare and shadow passes run once with the main world's values. Frame uniforms are swapped per pass, custom uniforms
 * are not.
 */
@ChaosApi.Since("0.1.0")
public interface AvelRegions {
    /** Whether the installed Avel can draw regions; false without a pack and on versions without support. */
    boolean isSupported();

    /** Adds or replaces the renderer of owner. */
    void register(String owner, AvelRegionRenderer renderer);

    /** Removes the renderer, overlay and pass policy of owner. */
    void unregister(String owner);

    /** Replaces the default policy of owner, which skips reflection, ray, bloom, ssao, spark and heat passes. */
    void setPassPolicy(String owner, AvelRegionPassPolicy policy);

    /** Adds or replaces the overlay of owner, drawn once per frame right after the final pass; null removes it. */
    void setOverlay(String owner, AvelRegionOverlay overlay);

    /**
     * Opens window for the nested level render that follows: points the pack's frame uniforms, the viewport and the
     * G-buffer at it. Only valid inside an AvelRegionRenderer call; nested regions are not allowed.
     *
     * @return false when the window covers no pixel of the frame; no region is open and the nested render must be skipped
     */
    boolean beginRegion(AvelRegionView view);

    /** Closes the window opened by beginRegion and restores the main world's frame state. */
    void endRegion();

    /** Whether a nested level render is inside a region (for mod renderers that draw only the main world). */
    boolean isRenderingRegion();
}

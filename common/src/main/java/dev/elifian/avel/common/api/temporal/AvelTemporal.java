package dev.elifian.avel.common.api.temporal;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.world.phys.AABB;

/**
 * Hints for temporal upscaling and anti-aliasing, which blend every frame into the accumulated ones. Content that
 * changes in a way motion vectors cannot describe leaves a trail until its history is rejected. Calls run on the
 * render thread and have no effect while no temporal pass runs.
 */
@ChaosApi.Since("0.1.0")
public interface AvelTemporal {
    /** The next resolved frame shows no accumulated history; use it after a camera cut or a jump of mod-drawn content. */
    void resetHistory();

    /**
     * Rejects the history of a window rectangle for this frame and the next one, so the pixels there, and the ones the
     * content leaves, converge from the current frame alone. Framebuffer pixels with the origin at the bottom left,
     * like {@code AvelRegionView}. Call it every frame while the content changes; beyond 16 zones per frame the extra
     * ones merge into one.
     */
    void rejectHistory(int x, int y, int width, int height);

    /**
     * Like {@link #rejectHistory(int, int, int, int)} for the screen area of a box in absolute level coordinates,
     * where it is now and where it was last frame. Covers the whole screen when the camera is inside the box or the
     * box reaches behind it.
     */
    void rejectHistory(AABB box);
}

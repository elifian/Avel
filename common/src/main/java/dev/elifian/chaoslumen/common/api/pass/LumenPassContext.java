package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslumen.common.api.control.LumenElementControl;
import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * The pack's render targets as seen by a {@link LumenPassCallback}. Texture and framebuffer values are OpenGL object
 * names, valid for the current frame only; the callback may bind and draw with them freely, ChaosLumen restores the
 * GL state it relies on afterwards.
 *
 * <p>Colour targets are double-buffered like the pack's own: {@link #colorTexture} is the texture later passes read,
 * {@link #colorWriteTexture} the other one. Write to the write texture and call {@link #flip} to make it the read
 * texture, or render in place into {@link #framebuffer} when the pass does not sample what it writes.</p>
 */
public interface LumenPassContext {
    /** Mod pass id. */
    String pass();

    /** Stage the pass runs in. */
    LumenStage stage();

    /** Weight 0..1 of the override that inserted the pass (see {@link LumenOverride}). */
    float weight();

    /** Internal render width of the screen-sized targets, in pixels. */
    int width();

    /** Internal render height of the screen-sized targets, in pixels. */
    int height();

    /** Current read texture of {@code colortex<index>} (0..15). */
    int colorTexture(int index);

    /** Write texture of {@code colortex<index>}; {@link #flip} it after writing. */
    int colorWriteTexture(int index);

    /** Swaps read and write texture of {@code colortex<index>}. */
    void flip(int index);

    /** {@code depthtex<index>} (0..2). */
    int depthTexture(int index);

    /** Sky override buffer (premultiplied RGBA, see {@link LumenElementControl}); {@code 0} when unused this frame. */
    int skyOverrideTexture();

    /**
     * Framebuffer whose colour attachment {@code i} is the current read texture of {@code colortex<indices[i]>}, with
     * {@code depthtex0} attached when {@code depth}; the viewport covers it. The framebuffer is not bound.
     */
    int framebuffer(boolean depth, int... indices);
}

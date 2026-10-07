package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;

/**
 * Chooses who renders each {@link LumenSkyElement}: the pack, vanilla, a mod, or nobody. Overrides follow the
 * {@link LumenOverride} rules (owner + priority, optional duration); the winning override's mode applies while its
 * weight is above 0.
 *
 * <p>Typical use: a mod that recolours the sky through its own mixins or draws a custom sky sets {@link LumenSkyElement#SKY}
 * to {@link LumenElementMode#VANILLA}: the whole sky section is drawn with vanilla shaders into the sky override buffer
 * and composited over the pack's final image at sky pixels, so the pack's deferred/composite sky code cannot overwrite
 * it while the pack still renders terrain, water, shadows and post-processing. Packs can react to the episode through
 * the {@code lumenSkyOverride} uniform (bit {@code 1 << element.ordinal()} set for every element composited from the
 * buffer) and sample the buffer as {@code uniform sampler2D lumen_skyOverride} (premultiplied alpha) from any program,
 * for example in a {@link LumenShaderInjection} of a composite pass.</p>
 *
 * <p>Modes set here apply in every dimension; {@link #within(LumenScope)} returns a view whose modes only apply in a
 * dimension, biome or region, so a dimension mod can draw its own sky only at home:
 * {@code elementControl().within(LumenScope.dimension(MY_DIMENSION)).setRenderer(override, LumenSkyElement.SKY,
 * renderer, true)}.</p>
 *
 * <p>All methods must be called on the render thread.</p>
 */
public interface LumenElementControl {
    /**
     * Sets the mode of {@code element}. {@link LumenElementMode#MOD} needs a renderer: use {@link #setRenderer}.
     *
     * @throws IllegalArgumentException for {@link LumenElementMode#MOD}
     */
    void setMode(LumenOverride override, LumenSkyElement element, LumenElementMode mode);

    /**
     * Puts {@code element} in {@link LumenElementMode#MOD} mode drawn by {@code renderer}.
     *
     * @param packShaded {@code true} routes the renderer's draws through the pack's program for the element,
     *                   {@code false} keeps them vanilla and untouched like {@link LumenElementMode#VANILLA}
     */
    void setRenderer(LumenOverride override, LumenSkyElement element, LumenElementRenderer renderer, boolean packShaded);

    /**
     * Removes {@code owner}'s override of {@code element} (after its fade-out): on this control every scope of it, on a
     * {@link #within} view only that scope's.
     */
    void clear(String owner, LumenSkyElement element);

    /**
     * View of this control whose overrides only apply while {@code scope} matches the camera; the mode switches when
     * the scope's weight crosses 0, so {@link LumenScope#blending} only delays it. Every scope of an owner is a
     * separate override of the element.
     */
    LumenElementControl within(LumenScope scope);

    /** Effective mode of {@code element} for the current frame. */
    LumenElementMode currentMode(LumenSkyElement element);
}

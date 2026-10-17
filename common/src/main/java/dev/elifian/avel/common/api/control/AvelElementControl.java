package dev.elifian.avel.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Selects the pack, vanilla, a mod renderer, or nothing for each sky and weather element. Vanilla and unshaded mod
 * output is composited over the pack through the sky override buffer.
 */
@ChaosApi.Since("0.1.0")
public interface AvelElementControl {
    /**
     * Sets an element's mode.
     *
     * @throws IllegalArgumentException when mode is MOD; register a renderer with setRenderer instead
     */
    void setMode(AvelOverride override, AvelSkyElement element, AvelElementMode mode);

    /**
     * Assigns a mod renderer to an element.
     *
     * @param packShaded true to use the pack program selected for the element; false to keep vanilla shading
     */
    void setRenderer(AvelOverride override, AvelSkyElement element, AvelElementRenderer renderer,
            boolean packShaded);

    /**
     * Removes an owner's override after its fade-out. The root control clears every scope; a scoped control clears
     * only its own scope.
     */
    void clear(String owner, AvelSkyElement element);

    /**
     * Returns a control limited to one camera scope. Element modes are discrete, so scope blending delays the switch
     * but does not blend the two renderers.
     */
    AvelElementControl within(AvelScope scope);

    AvelElementMode currentMode(AvelSkyElement element);
}

package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Selects the pack, vanilla, a mod renderer, or nothing for each sky and weather element. Vanilla and unshaded mod
 * output is composited over the pack through the sky override buffer.
 */
@ChaosApi.Since("0.1.0")
public interface LumenElementControl {
    /**
     * Sets an element's mode.
     *
     * @throws IllegalArgumentException when mode is MOD; register a renderer with setRenderer instead
     */
    void setMode(LumenOverride override, LumenSkyElement element, LumenElementMode mode);

    /**
     * Assigns a mod renderer to an element.
     *
     * @param packShaded true to use the pack program selected for the element; false to keep vanilla shading
     */
    void setRenderer(LumenOverride override, LumenSkyElement element, LumenElementRenderer renderer,
            boolean packShaded);

    /**
     * Removes an owner's override after its fade-out. The root control clears every scope; a scoped control clears
     * only its own scope.
     */
    void clear(String owner, LumenSkyElement element);

    /**
     * Returns a control limited to one camera scope. Element modes are discrete, so scope blending delays the switch
     * but does not blend the two renderers.
     */
    LumenElementControl within(LumenScope scope);

    LumenElementMode currentMode(LumenSkyElement element);
}

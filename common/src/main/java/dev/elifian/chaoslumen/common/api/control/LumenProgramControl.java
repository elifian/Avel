package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslib.common.api.ChaosApi;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import java.util.List;

/**
 * Disables or replaces pack programs and inserts mod passes. A disabled gbuffers program follows the pack fallback
 * chain; disabled final copies colortex0 to the screen, and disabled shadow keeps the previous shadow map.
 */
@ChaosApi.Since("0.1.0")
public interface LumenProgramControl {
    void setEnabled(LumenOverride override, String program, boolean enabled);

    /**
     * Replaces a fullscreen, compute, or final pass. A screen pass replacing final reads colortex0 as its input.
     */
    void replace(LumenOverride override, String program, LumenModPass replacement);

    /**
     * Inserts a pass at the requested point. Passes at the same point run by descending priority, then insertion
     * order. Reusing an id replaces the owner's previous pass with that id.
     */
    void insert(LumenOverride override, LumenPassPoint point, LumenModPass pass);

    void clearProgram(String owner, String program);

    void removePass(String owner, String passId);

    /** Whether program runs this frame after overrides (pack toggles not included). */
    boolean isEnabled(String program);

    /** Ids of the mod passes inserted at point, in execution order. */
    List<String> insertedPasses(LumenPassPoint point);
}

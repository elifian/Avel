package dev.elifian.chaoslumen.common.api.control;

import dev.elifian.chaoslumen.common.api.LumenApi;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import java.util.List;

/**
 * Switches pack programs and passes off, replaces them, and inserts mod passes into the pack's frame. Program names
 * are the pack's file stems ({@code gbuffers_clouds}, {@code deferred1}, {@code composite3}, {@code shadow},
 * {@code final}); see {@link LumenApi#passes} for the passes of the loaded pack. Overrides follow the
 * {@link LumenOverride} rules and apply while their weight is above 0.
 *
 * <p>Semantics of a disabled program: a fullscreen or compute pass is skipped; {@code final} copies {@code colortex0}
 * to the screen; {@code shadow} skips the shadow map (it keeps its last content); a gbuffers program resolves through
 * the pack's fallback chain like {@code program.<name>.enabled=false} in {@code shaders.properties}, down to vanilla
 * rendering when nothing is left.</p>
 *
 * <p>All methods must be called on the render thread.</p>
 */
public interface LumenProgramControl {
    /** Switches pack program {@code program} on or off; see the class description for what "off" means per kind. */
    void setEnabled(LumenOverride override, String program, boolean enabled);

    /**
     * Runs {@code replacement} instead of the pack's fullscreen/compute/final pass {@code program}. A
     * {@link LumenModPass#screen screen pass} replacing {@code final} reads {@code colortex0} as its screen image.
     */
    void replace(LumenOverride override, String program, LumenModPass replacement);

    /**
     * Inserts {@code pass} at {@code point}. Passes at one point run in descending priority, then insertion order.
     * Inserting a pass with the id of one of the owner's passes replaces it.
     */
    void insert(LumenOverride override, LumenPassPoint point, LumenModPass pass);

    /** Removes {@code owner}'s enable/replace overrides of {@code program}. */
    void clearProgram(String owner, String program);

    /** Removes {@code owner}'s inserted pass {@code passId}. */
    void removePass(String owner, String passId);

    /** Whether {@code program} runs this frame after overrides (pack toggles not included). */
    boolean isEnabled(String program);

    /** Ids of the mod passes inserted at {@code point}, in execution order. */
    List<String> insertedPasses(LumenPassPoint point);
}

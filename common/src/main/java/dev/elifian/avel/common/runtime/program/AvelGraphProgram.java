package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import org.jetbrains.annotations.Nullable;

/**
 * Linked program behind one {@link AvelGraphShader}: from the GLSL transformer for Iris packs, from the AvelSL linker for
 * native packs, built-in programs and mod passes alike. Owned and closed by the program registry, or by the plan
 * lifecycle once a re-import replaced it; every method is for the render thread, and none blocks on a compile.
 *
 * <p>{@code elementSet} is the element-variant set {@code AvelElementVariantSelector} picked for the frame,
 * {@code AvelElementVariantPlan.BASE_SET} when the pack declares none. Each set is a separate variant.
 */
public interface AvelGraphProgram {
    AvelGraphShader shader();

    /**
     * Returns the variant that draws batches of this key, or null while it compiles. The first call for a key and set
     * starts the compile; a failed compile returns {@link AvelProgramVariant.Failed} from then on.
     *
     * @param isShadow selects the shadow-pass injections of the key's family
     */
    @Nullable AvelProgramVariant draw(AvelDrawKey key, int elementSet, boolean isShadow);

    /**
     * Returns the fullscreen or compute variant, or null while it compiles. A plan activates only once every pass
     * variant it runs is non-null, so the executor never sees null here.
     */
    @Nullable AvelProgramVariant pass(int elementSet);

    void close();
}

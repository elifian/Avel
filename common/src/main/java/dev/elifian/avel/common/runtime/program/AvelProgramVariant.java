package dev.elifian.avel.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.List;

/**
 * Outcome of compiling one variant of an {@link AvelGraphProgram}: a linked pipeline, or the reason it failed. Owned by
 * the program; the pipeline is closed with it, never by a holder of the variant.
 */
public sealed interface AvelProgramVariant permits AvelProgramVariant.Linked, AvelProgramVariant.Failed {
    /**
     * @param colorOutputs graph resource id each fragment output location writes, in location order; empty for compute
     *     and depth-only variants. A scene draw attaches exactly these, in this order, out of the node's attachment union.
     * @param slots everything the variant samples, loads, stores or reads as a buffer
     * @param localSizeX work group width of a compute variant, which turns texel counts into group counts; 1 for draw
     *     variants, like localSizeY and localSizeZ
     */
    record Linked(ChaosGpuPipeline pipeline, List<String> colorOutputs, List<AvelSlotDeclaration> slots, int localSizeX, int localSizeY, int localSizeZ) implements AvelProgramVariant {
        public Linked {
            colorOutputs = List.copyOf(colorOutputs);
            slots = List.copyOf(slots);
        }

        public static Linked draw(ChaosGpuPipeline pipeline, List<String> colorOutputs, List<AvelSlotDeclaration> slots) {
            return new Linked(pipeline, colorOutputs, slots, 1, 1, 1);
        }
    }

    /** The variant will never link; the reason is already reported to the pack log. */
    record Failed(String program, String reason) implements AvelProgramVariant {
    }
}

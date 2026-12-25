package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;

/**
 * Pack program bound for host batches by {@link AvelSceneDraws#begin}: one entry of a scene table, owned by the bound
 * plan. A caller holds it only until the matching {@link AvelSceneDraws#end}; after a plan swap it may point at closed
 * GPU objects. Every accessor but {@link #geometry()} and {@link #step()} answers for the element set of the lookup
 * that returned the binding.
 */
public interface AvelDrawBinding {
    AvelGraphGeometry geometry();

    /** Returns the plan step of the scene node that draws the class. */
    int step();

    /**
     * Returns the linked pipeline in use, for the uniforms a host path writes itself: Sodium's layout uniforms, Flywheel
     * instancing, the DH model offset. Pack slots, attachments and render state are already set by begin.
     */
    ChaosGpuPipeline pipeline();

    AvelSlotTable slots();

    /** Returns the fixed-function state the pack sets for the class; host entries keep the batch's own state. */
    AvelGraphRaster raster();

    /**
     * Returns {@link #raster()} as render state for the attachments in output order: color writes, the pack's blends and
     * depth test, with host entries left unset. Nothing in the plan reads it after it is built: the scene begin path
     * writes the host's fields into it on every begin, so it holds the last batch's host state.
     */
    ChaosGpuRenderState renderState();

    /**
     * Returns positions in the step's {@code AvelPlanStep.Run.attachments()} of the color targets, in the order of the
     * variant's color outputs; owned by the binding, never written.
     */
    int[] colorAttachments();

    /** Returns the position of the depth attachment in the step's attachments, or -1 when the node attaches none. */
    int depthAttachment();
}

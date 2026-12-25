package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelPlanInputs;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import org.jetbrains.annotations.Nullable;

/**
 * The step an {@link AvelGraphEffect} or {@link AvelSceneSource} runs for: its node, the physical textures of its
 * accesses this frame and the frame inputs. One reused instance, valid only during the call it is passed to; render
 * thread only.
 */
public interface AvelEffectContext {
    AvelGraphNode node();

    ChaosGpuExecutor executor();

    /** Returns the number of accesses, in the node's declaration order (attachments included). */
    int accessCount();

    AvelGraphUsage usage(int access);

    /** Returns the definition of the resource the access touches: format, clear value, layers. */
    AvelGraphResource resource(int access);

    /**
     * Makes the step's batches attach texture in place of the access's plan texture until reset with null. Only inside
     * {@link AvelSceneSource#draw}, which resets every redirect it set before returning; barriers still cover the plan
     * texture only, so the caller orders its own textures.
     */
    void redirect(int access, @Nullable ChaosGpuTexture texture);

    /**
     * Returns the texture the access touches this frame: the current side of a pair, the slot of a history age, or the
     * host texture of a host resource. Owned by the executor; never closed or kept by the effect.
     */
    ChaosGpuTexture texture(int access);

    /** Returns the format the texture of a graph-owned texture access was allocated with. */
    ChaosGpuTextureFormat format(int access);

    /** Returns the flags and parameters of the frame, indexed as in the plan. */
    AvelPlanInputs inputs();

    /** Returns the render size in pixels, which differs from the screen size while upscaling. */
    int renderWidth();

    int renderHeight();

    /** Returns the output size in pixels. */
    int screenWidth();

    int screenHeight();
}

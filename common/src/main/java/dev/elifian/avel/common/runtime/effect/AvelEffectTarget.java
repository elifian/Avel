package dev.elifian.avel.common.runtime.effect;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuColorAttachment;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPassDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;

/**
 * Fullscreen render pass of an effect into one texture it is handed per frame. The descriptor is rebuilt only when the
 * texture changes, so a steady frame allocates nothing.
 */
final class AvelEffectTarget {
    private final String label;
    private final boolean isOverwritten;
    private ChaosGpuTexture texture;
    private ChaosGpuRenderPassDescriptor descriptor;

    /**
     * @param isOverwritten the pass covers every pixel, so the texture's contents need not load
     */
    AvelEffectTarget(String label, boolean isOverwritten) {
        this.label = label;
        this.isOverwritten = isOverwritten;
    }

    /** Unblended fullscreen state without depth, the state of every effect draw; the viewport is set per pass. */
    static ChaosGpuRenderState overlayState(ChaosGpuBlend blend) {
        return ChaosGpuRenderState.create()
                .depthWrite(false)
                .colorWrite(true)
                .depthTest(ChaosGpuCompare.ALWAYS)
                .cullMode(ChaosGpuRenderState.CullMode.NONE)
                .noScissor()
                .blend(blend);
    }

    ChaosGpuRenderPass begin(ChaosGpuExecutor executor, ChaosGpuTexture target) {
        if (target != this.texture) {
            this.texture = target;
            ChaosGpuColorAttachment color = this.isOverwritten ? ChaosGpuColorAttachment.overwrite(target) : ChaosGpuColorAttachment.load(target);
            this.descriptor = ChaosGpuRenderPassDescriptor.of(this.label, null, color);
        }
        return executor.beginRenderPass(this.descriptor);
    }
}

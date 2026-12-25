package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.runtime.graph.AvelDrawBinding;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelHostBatch;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;

/**
 * One open scene draw of a host that binds and releases in separate calls (Sodium, Flywheel, ChaosLib, DH): keeps the
 * binding between them. One per host path, render thread only.
 */
public final class AvelSceneBatch {
    private final AvelHostBatch batch;
    private @Nullable AvelSceneDraws sceneDraws;
    private @Nullable AvelDrawBinding binding;

    public AvelSceneBatch() {
        this(new AvelHostBatch());
    }

    public AvelSceneBatch(AvelHostBatch batch) {
        this.batch = batch;
    }

    /**
     * Binds the pack program of the key into the pass, whose vertex input is already set.
     *
     * @param depth depth drawn into instead of the node's, or null; see {@link AvelHostBatch#set}
     * @return the bound pipeline, or null when the batch stays with the host
     */
    public @Nullable ChaosGpuPipeline begin(AvelSceneDraws sceneDraws, ChaosGpuRenderPass pass, AvelDrawKey key, ChaosGpuBlend blend, ChaosGpuRenderState state, @Nullable ChaosGpuTexture albedo, int drawFlags, @Nullable ChaosGpuTexture depth) {
        if (this.binding != null) return null;
        this.batch.set(blend, state, albedo, drawFlags, depth);
        AvelDrawBinding binding = sceneDraws.begin(pass, key, this.batch);
        if (binding == null) return null;
        this.sceneDraws = sceneDraws;
        this.binding = binding;
        return binding.pipeline();
    }

    public boolean isOpen() {
        return this.binding != null;
    }

    public void setMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.sceneDraws.setMatrices(modelView, projection);
    }

    /** Ends the open draw; the caller closes the pass afterwards. No-op when none is open. */
    public void end() {
        AvelDrawBinding binding = this.binding;
        if (binding == null) return;
        this.binding = null;
        this.sceneDraws.end(binding);
    }
}

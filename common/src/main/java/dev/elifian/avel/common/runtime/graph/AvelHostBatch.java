package dev.elifian.avel.common.runtime.graph;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.function.IntFunction;
import org.jetbrains.annotations.Nullable;

/**
 * Host state of the batch {@link AvelSceneDraws#begin} binds next. Each host adapter owns one instance, refills it before
 * every begin and may refill it right after; begin copies what it needs and keeps no reference to the batch or its
 * values. Render thread only.
 */
public final class AvelHostBatch {
    private final IntFunction<@Nullable ChaosGpuTexture> shaderTextures;
    private ChaosGpuBlend blend = ChaosGpuBlend.OFF;
    private ChaosGpuRenderState state = ChaosGpuRenderState.create();
    private @Nullable ChaosGpuTexture albedo;
    private int drawFlags;
    private @Nullable ChaosGpuTexture depth;

    /** A batch whose host binds shader textures globally. */
    public AvelHostBatch() {
        this(index -> null);
    }

    /** @param shaderTextures the textures the host draw itself carries by sampler index, null for the globally bound ones */
    public AvelHostBatch(IntFunction<@Nullable ChaosGpuTexture> shaderTextures) {
        this.shaderTextures = shaderTextures;
    }

    /**
     * @param blend blend the host set for this batch; a scene draw keeps it unless the node blends the attachment itself
     * @param state depth test, depth write, cull and polygon offset as the host set them; begin takes the depth fields a
     *     {@code HOST} raster asks for and always the cull fields
     * @param albedo the texture the host bound as albedo, null for untextured batches; ignored when the key has no uv0
     * @param drawFlags {@code AVEL_DRAW_FLAG_*} bits the host path adds for this batch, such as unlit particles
     * @param depth depth the batch draws into instead of the node's, for geometry sources with their own depth; null keeps it
     */
    public void set(ChaosGpuBlend blend, ChaosGpuRenderState state, @Nullable ChaosGpuTexture albedo, int drawFlags, @Nullable ChaosGpuTexture depth) {
        this.blend = blend;
        this.state = state;
        this.albedo = albedo;
        this.drawFlags = drawFlags;
        this.depth = depth;
    }

    public ChaosGpuBlend blend() {
        return this.blend;
    }

    public ChaosGpuRenderState state() {
        return this.state;
    }

    public @Nullable ChaosGpuTexture albedo() {
        return this.albedo;
    }

    public @Nullable ChaosGpuTexture shaderTexture(int index) {
        return this.shaderTextures.apply(index);
    }

    public int drawFlags() {
        return this.drawFlags;
    }

    public @Nullable ChaosGpuTexture depth() {
        return this.depth;
    }
}

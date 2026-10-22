//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.elifian.avel.common.compat.sodium.AvelSodiumChunkRenderer;
import dev.elifian.avel.common.compat.sodium.AvelSodiumSectionDraws;
import dev.elifian.avel.common.compat.sodium.AvelSodiumTerrain;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.SharedQuadIndexBuffer;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class DefaultChunkRenderer09Mixin extends ShaderChunkRenderer implements AvelSodiumChunkRenderer {
    @Shadow
    @Final
    private SharedQuadIndexBuffer sharedIndexBuffer;

    @Shadow
    @Final
    private boolean[] shouldDraw;

    DefaultChunkRenderer09Mixin(ChunkVertexType vertexType) {
        super(vertexType);
    }

    @Shadow
    private static void fillCommandBuffer(MultiDrawBatch batch, RenderRegion renderRegion, SectionRenderDataStorage renderDataStorage, ChunkRenderList renderList, CameraTransform camera, TerrainRenderPass pass, boolean useBlockFaceCulling, boolean useIndexedTessellation) {
        throw new AssertionError();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$drawWithPackProgram(CallbackInfo ci, @Local(argsOnly = true) ChunkRenderMatrices matrices, @Local(argsOnly = true) ChunkRenderListIterable renderLists, @Local(argsOnly = true) TerrainRenderPass renderPass, @Local(argsOnly = true) CameraTransform camera, @Local(argsOnly = true) boolean indexedRenderingEnabled, @Local(argsOnly = true) OitStage stage) {
        if (stage == null && this.shouldDraw[DefaultTerrainRenderPasses.getPassIndex(renderPass)] && AvelSodiumTerrain.drawCamera(this, matrices, renderLists, renderPass, camera, indexedRenderingEnabled)) {
            ci.cancel();
        }
    }

    @Inject(method = "fillCommandBuffer", at = @At("HEAD"), remap = false)
    private static void avel$forgetSectionStarts(CallbackInfo ci, @Local(argsOnly = true) MultiDrawBatch batch) {
        AvelSodiumSectionDraws.beginFill(batch);
    }

    @ModifyExpressionValue(method = "fillCommandBuffer", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/util/iterator/ByteIterator;nextByteAsInt()I"), remap = false)
    private static int avel$recordSectionStart(int sectionIndex, @Local(argsOnly = true) MultiDrawBatch batch, @Local(argsOnly = true) RenderRegion region) {
        AvelSodiumSectionDraws.sectionStarts(batch.size, region.getChunkX() + LocalSectionIndex.unpackX(sectionIndex), region.getChunkY() + LocalSectionIndex.unpackY(sectionIndex), region.getChunkZ() + LocalSectionIndex.unpackZ(sectionIndex));
        return sectionIndex;
    }

    @Override
    public RenderPipeline avel$pipeline(TerrainRenderPass pass) {
        return this.compileProgram(pass, null);
    }

    @Override
    public GpuBuffer avel$sharedIndices(int elementCount) {
        this.sharedIndexBuffer.ensureCapacity(elementCount);
        return this.sharedIndexBuffer.getBufferObject();
    }

    @Override
    public MultiDrawBatch avel$fillCommands(MultiDrawBatch batch, RenderRegion region, SectionRenderDataStorage storage, ChunkRenderList renderList, CameraTransform camera, TerrainRenderPass pass, boolean useIndexedTessellation) {
        batch.clear();
        fillCommandBuffer(batch, region, storage, renderList, camera, pass, false, useIndexedTessellation);
        return batch;
    }
}

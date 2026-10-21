//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.elifian.avel.common.runtime.draw.host.AvelTerrainOcclusion;
import dev.elifian.avel.common.world.terrain.AvelFacedSectionMesh;
import dev.elifian.avel.common.world.terrain.AvelSectionSliceCache;
import dev.elifian.avel.common.world.terrain.AvelTerrainFacing;
import dev.elifian.avel.common.world.terrain.AvelVanillaTerrain;
import java.util.List;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelRendererSectionDrawMixin {
    @Unique
    private static ChunkSectionLayer[] avel$layers;

    @Shadow
    @Final
    LevelRenderState levelRenderState;

    @WrapOperation(method = "extractSectionDrawGroups", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;" + "values()[Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;"))
    private ChunkSectionLayer[] avel$reuseLayers(Operation<ChunkSectionLayer[]> original) {
        if (avel$layers == null) avel$layers = original.call();
        return avel$layers;
    }

    @WrapOperation(method = "extractSectionDrawGroups", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;getRenderSectionSlice(" + "Lnet/minecraft/client/renderer/chunk/SectionMesh;" + "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;)" + "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSectionBufferSlice;"))
    private SectionRenderDispatcher.RenderSectionBufferSlice avel$reuseSectionSlices(SectionRenderDispatcher dispatcher, SectionMesh mesh, ChunkSectionLayer layer, Operation<SectionRenderDispatcher.RenderSectionBufferSlice> original, @Local SectionMesh.SectionDraw draw) {
        if (draw == null) return null;
        if (!(mesh instanceof AvelSectionSliceCache cache)) return original.call(dispatcher, mesh, layer);
        SectionRenderDispatcher.RenderSectionBufferSlice slice = cache.avel$bufferSlice(layer);
        if (slice == null) {
            slice = original.call(dispatcher, mesh, layer);
            cache.avel$cacheBufferSlice(layer, slice);
        }
        return slice;
    }

    @WrapOperation(method = "extractSectionDrawGroups", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 2))
    private boolean avel$skipBackFacingQuads(List<DynamicGpuData.IndexedDraw> draws, Object sectionDraw, Operation<Boolean> original, @Local SectionRenderDispatcher.RenderSection section, @Local SectionMesh mesh, @Local ChunkSectionLayer layer) {
        int drawCount = draws.size();
        AvelFacedSectionMesh faced = mesh instanceof AvelFacedSectionMesh facedMesh && !AvelVanillaTerrain.isShadowPass() ? facedMesh : null;
        int offset = faced == null ? -1 : faced.avel$facingOffset(layer);
        if (offset < 0) {
            original.call(draws, sectionDraw);
        } else {
            AvelTerrainFacing.addVisibleDraws(draws, (DynamicGpuData.IndexedDraw) sectionDraw, faced.avel$quadsPerFacing(), offset, section.getRenderOrigin(), this.levelRenderState.cameraRenderState.pos);
        }
        if (!layer.translucent()) AvelTerrainOcclusion.countOpaqueDraws(draws.size() - drawCount);
        return true;
    }

    @WrapOperation(method = "prepareChunkRendersIndirect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeChunkSectionCommands(Ljava/util/List;)" + "[Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice[] avel$captureOpaqueCommands(DynamicGpuData data, List<List<DynamicGpuData.IndexedDraw>> batchedDraws, Operation<GpuBufferSlice[]> original) {
        AvelTerrainOcclusion.beginBatch(!AvelVanillaTerrain.isShadowPass());
        return original.call(data, batchedDraws);
    }

    @WrapOperation(method = "prepareChunkRendersIndirect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeChunkSectionsInstanced(Ljava/util/List;)" + "Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice avel$captureSectionOrigins(DynamicGpuData data, List<DynamicGpuData.ChunkSectionInfo> infos, Operation<GpuBufferSlice> original) {
        AvelTerrainOcclusion.captureSections(infos);
        return original.call(data, infos);
    }
}

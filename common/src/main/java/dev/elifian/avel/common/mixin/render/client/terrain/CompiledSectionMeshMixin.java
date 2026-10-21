//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.mojang.blaze3d.vertex.MeshData;
import dev.elifian.avel.common.world.terrain.AvelFacedSectionMesh;
import dev.elifian.avel.common.world.terrain.AvelSectionSliceCache;
import dev.elifian.avel.common.world.terrain.AvelTerrainFacing;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.TranslucencyPointOfView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CompiledSectionMesh.class)
abstract class CompiledSectionMeshMixin implements AvelFacedSectionMesh, AvelSectionSliceCache {
    @Unique
    private final SectionRenderDispatcher.RenderSectionBufferSlice[] avel$bufferSlices = new SectionRenderDispatcher.RenderSectionBufferSlice[ChunkSectionLayer.values().length];

    @Unique
    private int[] avel$quadsPerFacing;

    @Unique
    private int avel$facedLayers;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void avel$groupQuadsByFacing(TranslucencyPointOfView pointOfView, SectionCompiler.Results results, long compileTaskStartTimeNs, CallbackInfo ci) {
        for (Map.Entry<ChunkSectionLayer, MeshData> layer : results.renderedLayers.entrySet()) {
            MeshData mesh = layer.getValue();
            if (!layer.getKey().translucent() && mesh.indexBuffer() == null) {
                if (this.avel$quadsPerFacing == null) {
                    this.avel$quadsPerFacing = new int[this.avel$bufferSlices.length * AvelTerrainFacing.FACING_COUNT];
                }
                int ordinal = layer.getKey().ordinal();
                AvelTerrainFacing.groupQuads(mesh, this.avel$quadsPerFacing, ordinal * AvelTerrainFacing.FACING_COUNT);
                this.avel$facedLayers |= 1 << ordinal;
            }
        }
    }

    @Override
    public int[] avel$quadsPerFacing() {
        return this.avel$quadsPerFacing;
    }

    @Override
    public int avel$facingOffset(ChunkSectionLayer layer) {
        int ordinal = layer.ordinal();
        return (this.avel$facedLayers & 1 << ordinal) != 0 ? ordinal * AvelTerrainFacing.FACING_COUNT : -1;
    }

    @Override
    public SectionRenderDispatcher.RenderSectionBufferSlice avel$bufferSlice(ChunkSectionLayer layer) {
        return this.avel$bufferSlices[layer.ordinal()];
    }

    @Override
    public void avel$cacheBufferSlice(ChunkSectionLayer layer, SectionRenderDispatcher.RenderSectionBufferSlice slice) {
        this.avel$bufferSlices[layer.ordinal()] = slice;
    }

    @Override
    public void avel$forgetBufferSlices() {
        Arrays.fill(this.avel$bufferSlices, null);
    }
}

//#file-if MC >= 26.3
package dev.elifian.avel.common.compat.sodium;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;

public interface AvelSodiumChunkRenderer {
    RenderPipeline avel$pipeline(TerrainRenderPass pass);

    GpuBuffer avel$sharedIndices(int elementCount);

    MultiDrawBatch avel$fillCommands(MultiDrawBatch batch, RenderRegion region, SectionRenderDataStorage storage, ChunkRenderList renderList, CameraTransform camera, TerrainRenderPass pass, boolean useIndexedTessellation);
}

//#file-if MC >= 26.3
package dev.elifian.avel.common.world.terrain;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

public interface AvelSectionSliceCache {
    SectionRenderDispatcher.RenderSectionBufferSlice avel$bufferSlice(ChunkSectionLayer layer);

    void avel$cacheBufferSlice(ChunkSectionLayer layer, SectionRenderDispatcher.RenderSectionBufferSlice slice);

    void avel$forgetBufferSlices();
}

//#file-if MC >= 26.3
package dev.elifian.avel.common.world.terrain;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

public interface AvelFacedSectionMesh {
    int[] avel$quadsPerFacing();

    int avel$facingOffset(ChunkSectionLayer layer);
}

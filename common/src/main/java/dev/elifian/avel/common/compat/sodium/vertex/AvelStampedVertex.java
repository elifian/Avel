//#if MC >= 1.21.1
package dev.elifian.avel.common.compat.sodium.vertex;

import dev.elifian.avel.common.world.terrain.AvelTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;

public interface AvelStampedVertex {
    long avel$getStamp();

    void avel$setStamp(long stamp);

    static long stampOf(ChunkVertexEncoder.Vertex vertex) {
        return ((AvelStampedVertex) vertex).avel$getStamp();
    }

    static void stampWithCurrentBlock(ChunkVertexEncoder.Vertex[] vertices) {
        long currentBlockStamp = AvelTerrainVertex.currentStamp();
        for (ChunkVertexEncoder.Vertex vertex : vertices) {
            ((AvelStampedVertex) vertex).avel$setStamp(currentBlockStamp);
        }
    }

    static void copyStamp(ChunkVertexEncoder.Vertex source, ChunkVertexEncoder.Vertex target) {
        ((AvelStampedVertex) target).avel$setStamp(stampOf(source));
    }
}
//#endif

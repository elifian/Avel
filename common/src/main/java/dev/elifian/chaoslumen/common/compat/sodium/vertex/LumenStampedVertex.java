//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.vertex;

import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;

public interface LumenStampedVertex {
    long chaosLumen$getStamp();

    void chaosLumen$setStamp(long stamp);

    static long stampOf(ChunkVertexEncoder.Vertex vertex) {
        return ((LumenStampedVertex) vertex).chaosLumen$getStamp();
    }

    static void stampWithCurrentBlock(ChunkVertexEncoder.Vertex[] vertices) {
        long currentBlockStamp = LumenTerrainVertex.currentStamp();
        for (ChunkVertexEncoder.Vertex vertex : vertices) {
            ((LumenStampedVertex) vertex).chaosLumen$setStamp(currentBlockStamp);
        }
    }

    static void copyStamp(ChunkVertexEncoder.Vertex source, ChunkVertexEncoder.Vertex target) {
        ((LumenStampedVertex) target).chaosLumen$setStamp(stampOf(source));
    }
}
//#endif

//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.compat.sodium.vertex;

import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.CORNERS_PER_QUAD;

import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
import net.caffeinemc.mods.sodium.api.util.ColorABGR;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;

final class LumenSodiumChunkVertexEncoder implements ChunkVertexEncoder {
    // Not ChunkMeshFormats.COMPACT: Veil (bundled with Sable) replaces that field with its own wider layout.
    private final ChunkVertexEncoder compactEncoder = new CompactChunkVertex().getEncoder();
    private final LumenTerrainVertex quad = new LumenTerrainVertex();

    @Override
    public long write(long quadAddress, int materialBits, ChunkVertexEncoder.Vertex[] vertices, int sectionIndex) {
        this.compactEncoder.write(quadAddress, materialBits, vertices, sectionIndex);
        LumenChunkVertexWriter.spreadPackedCompactQuad(quadAddress);
        if (LumenWorld.hasSeparateAo()) {
            writeTintWithAmbientOcclusionInAlpha(quadAddress, vertices);
        }
        writeTerrainAttributes(quadAddress, vertices);
        return LumenChunkVertexWriter.nextQuadAddress(quadAddress);
    }

    private static void writeTintWithAmbientOcclusionInAlpha(long quadAddress, ChunkVertexEncoder.Vertex[] vertices) {
        for (int corner = 0; corner < CORNERS_PER_QUAD; corner++) {
            ChunkVertexEncoder.Vertex vertex = vertices[corner];
            int tintWithAmbientOcclusion = ColorABGR.withAlpha(vertex.color, vertex.ao);
            LumenChunkVertexWriter.writeColor(LumenChunkVertexWriter.cornerAddress(quadAddress, corner),
                    tintWithAmbientOcclusion);
        }
    }

    private void writeTerrainAttributes(long quadAddress, ChunkVertexEncoder.Vertex[] vertices) {
        for (int corner = 0; corner < CORNERS_PER_QUAD; corner++) {
            ChunkVertexEncoder.Vertex vertex = vertices[corner];
            this.quad.setCorner(corner, vertex.x, vertex.y, vertex.z, vertex.u, vertex.v,
                    LumenStampedVertex.stampOf(vertex));
        }
        LumenChunkVertexWriter.writeTerrainAttributes(this.quad, quadAddress);
    }
}
//#endif

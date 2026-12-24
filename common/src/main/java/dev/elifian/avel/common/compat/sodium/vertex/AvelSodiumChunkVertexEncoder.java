//#file-if MC >= 1.21.1
package dev.elifian.avel.common.compat.sodium.vertex;

import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.CORNERS_PER_QUAD;

import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.draw.AvelTerrainVertex;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import net.caffeinemc.mods.sodium.api.util.ColorABGR;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;

final class AvelSodiumChunkVertexEncoder implements ChunkVertexEncoder {

    private final ChunkVertexEncoder compactEncoder = new CompactChunkVertex().getEncoder();
    private final AvelTerrainVertex quad = new AvelTerrainVertex();

    @Override
    public long write(long quadAddress, int materialBits, ChunkVertexEncoder.Vertex[] vertices, int sectionIndex) {
        this.compactEncoder.write(quadAddress, materialBits, vertices, sectionIndex);
        AvelChunkVertexWriter.spreadPackedCompactQuad(quadAddress);
        if (AvelWorld.hasSeparateAo()) writeTintWithAmbientOcclusionInAlpha(quadAddress, vertices);
        writeTerrainAttributes(quadAddress, vertices);
        return AvelChunkVertexWriter.nextQuadAddress(quadAddress);
    }

    private static void writeTintWithAmbientOcclusionInAlpha(long quadAddress, ChunkVertexEncoder.Vertex[] vertices) {
        for (int corner = 0; corner < CORNERS_PER_QUAD; corner++) {
            ChunkVertexEncoder.Vertex vertex = vertices[corner];
            int tintWithAmbientOcclusion = ColorABGR.withAlpha(vertex.color, vertex.ao);
            AvelChunkVertexWriter.writeColor(AvelChunkVertexWriter.cornerAddress(quadAddress, corner), tintWithAmbientOcclusion);
        }
    }

    private void writeTerrainAttributes(long quadAddress, ChunkVertexEncoder.Vertex[] vertices) {
        for (int corner = 0; corner < CORNERS_PER_QUAD; corner++) {
            ChunkVertexEncoder.Vertex vertex = vertices[corner];
            this.quad.setCorner(corner, vertex.x, vertex.y, vertex.z, vertex.u, vertex.v, AvelStampedVertex.stampOf(vertex));
        }
        this.quad.setAxisShortcuts(AvelRuntimeManager.get().setting(AvelConfig.TERRAIN_AXIS_SHORTCUTS));
        AvelChunkVertexWriter.writeTerrainAttributes(this.quad, quadAddress);
    }
}

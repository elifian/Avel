package dev.elifian.avel.common.compat.sodium.vertex;

import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.COLOR_OFFSET;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.COMPACT_VERTEX_BYTES;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.CORNERS_PER_QUAD;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.STRIDE;
import static dev.elifian.avel.common.compat.sodium.vertex.AvelChunkVertexLayout.TERRAIN_ATTRIBUTES_OFFSET;

import dev.elifian.avel.common.world.terrain.AvelTerrainVertex;
import org.lwjgl.system.MemoryUtil;

public final class AvelChunkVertexWriter {
    private static final int LAST_CORNER = CORNERS_PER_QUAD - 1;

    private AvelChunkVertexWriter() {
    }

    public static long cornerAddress(long quadAddress, int corner) {
        return quadAddress + (long) corner * STRIDE;
    }

    public static long nextVertexAddress(long vertexAddress) {
        return vertexAddress + STRIDE;
    }

    public static long nextQuadAddress(long quadAddress) {
        return cornerAddress(quadAddress, CORNERS_PER_QUAD);
    }

    public static long quadAddressFromLastCorner(long lastCornerAddress) {
        return lastCornerAddress - (long) LAST_CORNER * STRIDE;
    }

    public static void spreadPackedCompactQuad(long quadAddress) {
        for (int corner = LAST_CORNER; corner > 0; corner--) {
            long packedCornerAddress = quadAddress + (long) corner * COMPACT_VERTEX_BYTES;
            MemoryUtil.memCopy(packedCornerAddress, cornerAddress(quadAddress, corner), COMPACT_VERTEX_BYTES);
        }
    }

    public static void writeColor(long vertexAddress, int abgrColor) {
        MemoryUtil.memPutInt(vertexAddress + COLOR_OFFSET, abgrColor);
    }

    public static void writeTerrainAttributes(AvelTerrainVertex quad, long quadAddress) {
        quad.writeExtraBytes(quadAddress + TERRAIN_ATTRIBUTES_OFFSET, STRIDE);
    }

    public static void clearTerrainAttributes(long vertexAddress) {
        MemoryUtil.memSet(vertexAddress + TERRAIN_ATTRIBUTES_OFFSET, 0, AvelTerrainVertex.EXTRA_BYTES);
    }
}

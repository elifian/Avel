package dev.elifian.chaoslumen.common.compat.sodium.vertex;

import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.COLOR_OFFSET;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.COMPACT_VERTEX_BYTES;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.CORNERS_PER_QUAD;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.STRIDE;
import static dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenChunkVertexLayout.TERRAIN_ATTRIBUTES_OFFSET;

import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
import org.lwjgl.system.MemoryUtil;

public final class LumenChunkVertexWriter {
    private static final int LAST_CORNER = CORNERS_PER_QUAD - 1;

    private LumenChunkVertexWriter() {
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

    public static void writeTerrainAttributes(LumenTerrainVertex quad, long quadAddress) {
        quad.writeExtraBytes(quadAddress + TERRAIN_ATTRIBUTES_OFFSET, STRIDE);
    }

    public static void clearTerrainAttributes(long vertexAddress) {
        MemoryUtil.memSet(vertexAddress + TERRAIN_ATTRIBUTES_OFFSET, 0, LumenTerrainVertex.EXTRA_BYTES);
    }
}

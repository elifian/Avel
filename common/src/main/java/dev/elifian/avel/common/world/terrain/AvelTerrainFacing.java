//#file-if MC >= 26.3
package dev.elifian.avel.common.world.terrain;

import com.mojang.blaze3d.vertex.MeshData;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

public final class AvelTerrainFacing {
    private static final int POSITIVE_X = 0;
    private static final int POSITIVE_Z = 1;
    private static final int POSITIVE_Y = 2;
    private static final int UNASSIGNED = 3;
    private static final int NEGATIVE_X = 4;
    private static final int NEGATIVE_Z = 5;
    private static final int NEGATIVE_Y = 6;
    public static final int FACING_COUNT = 7;
    private static final int CORNERS = 4;
    private static final int INDICES_PER_QUAD = 6;
    private static final int Y_OFFSET = Float.BYTES;
    private static final int Z_OFFSET = 2 * Float.BYTES;
    private static final float SECTION_SIZE = 16.0f;
    private static final float PLANE_MARGIN = 2.0f;
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private AvelTerrainFacing() {
    }

    public static void groupQuads(MeshData mesh, int[] quadsPerFacing, int offset) {
        int vertexSize = mesh.drawState().format().getVertexSize();
        int quadCount = mesh.drawState().vertexCount() / CORNERS;
        int quadBytes = vertexSize * CORNERS;
        long vertices = MemoryUtil.memAddress(mesh.vertexBuffer());
        Scratch scratch = SCRATCH.get();
        scratch.reserve(quadCount, quadCount * quadBytes);
        for (int quad = 0; quad < quadCount; quad++) {
            int facing = facing(vertices + (long) quad * quadBytes, vertexSize);
            scratch.facings[quad] = (byte) facing;
            quadsPerFacing[offset + facing]++;
        }
        MemoryUtil.memCopy(vertices, scratch.address, (long) quadCount * quadBytes);
        int[] nextQuad = scratch.nextQuad;
        int firstQuad = 0;
        for (int facing = 0; facing < FACING_COUNT; facing++) {
            nextQuad[facing] = firstQuad;
            firstQuad += quadsPerFacing[offset + facing];
        }
        for (int quad = 0; quad < quadCount; quad++) {
            int target = nextQuad[scratch.facings[quad]]++;
            MemoryUtil.memCopy(scratch.address + (long) quad * quadBytes, vertices + (long) target * quadBytes, quadBytes);
        }
    }

    public static void addVisibleDraws(List<DynamicGpuData.IndexedDraw> draws, DynamicGpuData.IndexedDraw section, int[] quadsPerFacing, int offset, BlockPos origin, Vec3 camera) {
        int visible = visibleFacings((float) (camera.x - origin.getX()), (float) (camera.y - origin.getY()), (float) (camera.z - origin.getZ()));
        int quad = 0;
        int runStart = -1;
        for (int facing = 0; facing < FACING_COUNT; facing++) {
            int count = quadsPerFacing[offset + facing];
            if (count == 0) continue;
            if ((visible & 1 << facing) != 0) {
                if (runStart < 0) runStart = quad;
            } else if (runStart >= 0) {
                draws.add(range(section, runStart, quad));
                runStart = -1;
            }
            quad += count;
        }
        if (runStart == 0 && quad * INDICES_PER_QUAD == section.indexCount()) draws.add(section);
        else if (runStart >= 0) draws.add(range(section, runStart, quad));
    }

    private static DynamicGpuData.IndexedDraw range(DynamicGpuData.IndexedDraw section, int firstQuad, int endQuad) {
        return new DynamicGpuData.IndexedDraw((endQuad - firstQuad) * INDICES_PER_QUAD, section.instanceCount(), section.firstIndex(), section.baseVertex() + firstQuad * CORNERS, section.baseInstance());
    }

    private static int visibleFacings(float x, float y, float z) {
        int visible = 1 << UNASSIGNED;
        visible |= x > -PLANE_MARGIN ? 1 << POSITIVE_X : 0;
        visible |= x < SECTION_SIZE + PLANE_MARGIN ? 1 << NEGATIVE_X : 0;
        visible |= y > -PLANE_MARGIN ? 1 << POSITIVE_Y : 0;
        visible |= y < SECTION_SIZE + PLANE_MARGIN ? 1 << NEGATIVE_Y : 0;
        visible |= z > -PLANE_MARGIN ? 1 << POSITIVE_Z : 0;
        visible |= z < SECTION_SIZE + PLANE_MARGIN ? 1 << NEGATIVE_Z : 0;
        return visible;
    }

    private static int facing(long quad, int vertexSize) {
        long second = quad + vertexSize;
        long third = second + vertexSize;
        long fourth = third + vertexSize;
        float x = MemoryUtil.memGetFloat(quad);
        float y = MemoryUtil.memGetFloat(quad + Y_OFFSET);
        float z = MemoryUtil.memGetFloat(quad + Z_OFFSET);
        float firstEdgeX = MemoryUtil.memGetFloat(second) - x;
        float firstEdgeY = MemoryUtil.memGetFloat(second + Y_OFFSET) - y;
        float firstEdgeZ = MemoryUtil.memGetFloat(second + Z_OFFSET) - z;
        float secondEdgeX = MemoryUtil.memGetFloat(third) - x;
        float secondEdgeY = MemoryUtil.memGetFloat(third + Y_OFFSET) - y;
        float secondEdgeZ = MemoryUtil.memGetFloat(third + Z_OFFSET) - z;
        if (firstEdgeX == 0.0f && secondEdgeX == 0.0f && MemoryUtil.memGetFloat(fourth) == x) {
            return direction(firstEdgeY * secondEdgeZ - firstEdgeZ * secondEdgeY, POSITIVE_X, NEGATIVE_X);
        }
        if (firstEdgeY == 0.0f && secondEdgeY == 0.0f && MemoryUtil.memGetFloat(fourth + Y_OFFSET) == y) {
            return direction(firstEdgeZ * secondEdgeX - firstEdgeX * secondEdgeZ, POSITIVE_Y, NEGATIVE_Y);
        }
        if (firstEdgeZ == 0.0f && secondEdgeZ == 0.0f && MemoryUtil.memGetFloat(fourth + Z_OFFSET) == z) {
            return direction(firstEdgeX * secondEdgeY - firstEdgeY * secondEdgeX, POSITIVE_Z, NEGATIVE_Z);
        }
        return UNASSIGNED;
    }

    private static int direction(float normal, int positive, int negative) {
        if (normal > 0.0f) return positive;
        return normal < 0.0f ? negative : UNASSIGNED;
    }

    private static final class Scratch {
        private final int[] nextQuad = new int[FACING_COUNT];
        private byte[] facings = new byte[0];
        private ByteBuffer vertices = ByteBuffer.allocateDirect(0);
        private long address = MemoryUtil.memAddress(this.vertices);

        private void reserve(int quadCount, int bytes) {
            if (this.facings.length < quadCount) this.facings = new byte[quadCount];
            if (this.vertices.capacity() < bytes) {
                this.vertices = ByteBuffer.allocateDirect(bytes);
                this.address = MemoryUtil.memAddress(this.vertices);
            }
        }
    }
}

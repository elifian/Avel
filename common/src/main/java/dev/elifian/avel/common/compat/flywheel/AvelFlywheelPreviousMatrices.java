//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.engine_room.flywheel.backend.engine.CpuArena;
import dev.engine_room.flywheel.backend.engine.embed.EnvironmentStorage;
import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;

/**
 * Last frame's composed embedding matrices (contraptions, sub-levels), copied from Flywheel's matrix arena in its own layout
 * before each flush, so pack programs can place embedded geometry where it was a frame ago for motion vectors. Render thread only.
 */
public final class AvelFlywheelPreviousMatrices {
    static final String STORAGE_BLOCK = "AvelFlwPreviousMatrices";
    static final String MODEL_UNIFORM = "avel_flwPreviousModelMatrix";
    private static final int POSE_BYTES = 64;
    private static final FloatBuffer POSE = BufferUtils.createFloatBuffer(16);

    private static long matrices;
    private static long matricesBytes;
    private static int buffer;
    private static boolean isUploaded;
    private static int instancedIndex;

    private AvelFlywheelPreviousMatrices() {
    }

    /** Called before Flywheel overwrites the arena with this frame's matrices. */
    public static void keep(CpuArena arena) {
        long bytes = arena.byteCapacity();
        if (bytes > matricesBytes) {
            matrices = MemoryUtil.nmemRealloc(matrices, bytes);
            matricesBytes = bytes;
        }
        MemoryUtil.memCopy(arena.indexToPointer(0), matrices, bytes);
        isUploaded = false;
    }

    /** An environment flushed for the first time has no previous frame, so it starts at rest. */
    public static void startAtRest(CpuArena arena, int index) {
        MemoryUtil.memCopy(arena.indexToPointer(index), matrices + (long) index * EnvironmentStorage.MATRIX_SIZE_BYTES, EnvironmentStorage.MATRIX_SIZE_BYTES);
    }

    /** The instancing backend sets one environment per draw; remembers whose matrix {@link #uploadInstanced} sends. */
    public static void selectInstanced(int index) {
        instancedIndex = index;
    }

    static void bindIndirect(int binding) {
        if (matricesBytes == 0) return;
        if (buffer == 0) buffer = GL15.glGenBuffers();
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, binding, buffer);
        if (isUploaded) return;
        GL15.nglBufferData(GL43.GL_SHADER_STORAGE_BUFFER, matricesBytes, matrices, GL15.GL_STREAM_DRAW);
        isUploaded = true;
    }

    static void uploadInstanced(int location) {
        long offset = (long) instancedIndex * EnvironmentStorage.MATRIX_SIZE_BYTES;
        if (offset + POSE_BYTES > matricesBytes) return;
        MemoryUtil.memCopy(matrices + offset, MemoryUtil.memAddress(POSE.clear()), POSE_BYTES);
        GL20.glUniformMatrix4fv(location, false, POSE);
    }
}

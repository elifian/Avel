//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.compat.flywheel;

import dev.engine_room.flywheel.backend.engine.uniform.Uniforms;
import java.nio.FloatBuffer;
import org.joml.Matrix4fc;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL40;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;

public final class AvelFlywheelShadowCull {
    private static final int TARGET_BINDING = 2;
    private static final int MODEL_BINDING = 3;
    private static final int DRAW_BINDING = 4;
    private static final long CULL_NEAR_OFFSET = 96L;
    private static final int PACKED_PLANE_FLOATS = 24;
    private static final int CULL_FRAME_FLOATS = PACKED_PLANE_FLOATS + 1;
    private static final FloatBuffer CULL_FRAME = BufferUtils.createFloatBuffer(CULL_FRAME_FLOATS);
    private static final float[] PLANES = new float[PACKED_PLANE_FLOATS];
    private static final GrowingBuffer FRAME_BLOCK = new GrowingBuffer();
    private static long frameBlockSize;
    private static AvelFlywheelShadowCull current;

    private final GrowingBuffer targets = new GrowingBuffer();
    private final GrowingBuffer models = new GrowingBuffer();
    private final GrowingBuffer draws = new GrowingBuffer();
    private long targetBytes;
    private long modelBytes;
    private long drawBytes;

    public static void keepOccludedInstances(long frameUniforms) {
        MemoryUtil.memPutFloat(frameUniforms + CULL_NEAR_OFFSET, Float.MAX_VALUE);
    }

    public static void beforeSnapshots() {
        GL42.glMemoryBarrier(GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    public static void prepareFrame(Matrix4fc cullViewProjection) {
        int source = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, Uniforms.FRAME_INDEX);
        frameBlockSize = GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE, Uniforms.FRAME_INDEX);
        if (frameBlockSize == 0) frameBlockSize = bufferSize(source);
        FRAME_BLOCK.copyFrom(source, frameBlockSize);
        packPlanes(cullViewProjection);
        CULL_FRAME.clear().put(PLANES).put(Float.MAX_VALUE).flip();
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, FRAME_BLOCK.handle);
        GL15.glBufferSubData(GL31.GL_COPY_WRITE_BUFFER, 0L, CULL_FRAME);
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
    }

    public static AvelFlywheelShadowCull current() {
        return current;
    }

    public void snapshot(int modelSource, long modelBytes, int drawSource, long drawBytes, long targetBytes) {
        this.modelBytes = modelBytes;
        this.drawBytes = drawBytes;
        this.targetBytes = targetBytes;
        if (!hasSnapshot()) return;
        this.models.copyFrom(modelSource, modelBytes);
        this.draws.copyFrom(drawSource, drawBytes);
        this.targets.reserve(targetBytes);
    }

    public boolean begin() {
        if (!hasSnapshot()) return false;
        current = this;
        return true;
    }

    public static void end() {
        current = null;
    }

    public void bindForCull() {
        bindStorage(TARGET_BINDING, this.targets, this.targetBytes);
        bindStorage(MODEL_BINDING, this.models, this.modelBytes);
        GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, Uniforms.FRAME_INDEX, FRAME_BLOCK.handle, 0L, frameBlockSize);
    }

    public void bindForApply() {
        bindStorage(MODEL_BINDING, this.models, this.modelBytes);
        bindStorage(DRAW_BINDING, this.draws, this.drawBytes);
    }

    public void bindForDraw() {
        bindStorage(TARGET_BINDING, this.targets, this.targetBytes);
        bindStorage(MODEL_BINDING, this.models, this.modelBytes);
        bindStorage(DRAW_BINDING, this.draws, this.drawBytes);
        GL15.glBindBuffer(GL40.GL_DRAW_INDIRECT_BUFFER, this.draws.handle);
    }

    public void delete() {
        this.targets.delete();
        this.models.delete();
        this.draws.delete();
        this.modelBytes = 0L;
        this.drawBytes = 0L;
        this.targetBytes = 0L;
    }

    private boolean hasSnapshot() {
        return this.modelBytes > 0L && this.drawBytes > 0L && this.targetBytes > 0L;
    }

    private static void bindStorage(int binding, GrowingBuffer buffer, long size) {
        GL30.glBindBufferRange(GL43.GL_SHADER_STORAGE_BUFFER, binding, buffer.handle, 0L, size);
    }

    private static long bufferSize(int buffer) {
        GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, buffer);
        long size = GL15.glGetBufferParameteri(GL31.GL_COPY_READ_BUFFER, GL15.GL_BUFFER_SIZE);
        GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, 0);
        return size;
    }

    private static void packPlanes(Matrix4fc m) {
        packPlane(0, m.m03() + m.m00(), m.m13() + m.m10(), m.m23() + m.m20(), m.m33() + m.m30());
        packPlane(1, m.m03() - m.m00(), m.m13() - m.m10(), m.m23() - m.m20(), m.m33() - m.m30());
        packPlane(2, m.m03() + m.m01(), m.m13() + m.m11(), m.m23() + m.m21(), m.m33() + m.m31());
        packPlane(3, m.m03() - m.m01(), m.m13() - m.m11(), m.m23() - m.m21(), m.m33() - m.m31());
        packPlane(4, m.m03() + m.m02(), m.m13() + m.m12(), m.m23() + m.m22(), m.m33() + m.m32());
        packPlane(5, m.m03() - m.m02(), m.m13() - m.m12(), m.m23() - m.m22(), m.m33() - m.m32());
    }

    private static void packPlane(int plane, float x, float y, float z, float w) {
        float inverseLength = 1.0f / (float) Math.sqrt(x * x + y * y + z * z);
        int base = plane < 4 ? plane : 16 + plane - 4;
        int stride = plane < 4 ? 4 : 2;
        PLANES[base] = x * inverseLength;
        PLANES[base + stride] = y * inverseLength;
        PLANES[base + 2 * stride] = z * inverseLength;
        PLANES[base + 3 * stride] = w * inverseLength;
    }

    private static final class GrowingBuffer {
        private int handle;
        private long capacity;

        void copyFrom(int source, long size) {
            reserve(size);
            GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, source);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, this.handle);
            GL31.glCopyBufferSubData(GL31.GL_COPY_READ_BUFFER, GL31.GL_COPY_WRITE_BUFFER, 0L, 0L, size);
            GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, 0);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
        }

        void reserve(long size) {
            if (size <= this.capacity) return;
            if (this.handle == 0) this.handle = GL15.glGenBuffers();
            this.capacity = Long.highestOneBit(size) << 1;
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, this.handle);
            GL15.glBufferData(GL31.GL_COPY_WRITE_BUFFER, this.capacity, GL15.GL_DYNAMIC_COPY);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
        }

        void delete() {
            if (this.handle != 0) GL15.glDeleteBuffers(this.handle);
            this.handle = 0;
            this.capacity = 0L;
        }
    }
}

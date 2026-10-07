package dev.elifian.chaoslumen.common.runtime.uniform;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

public final class LumenFrameWriter implements AutoCloseable {
    private static final int BYTES_PER_COMPONENT = 4;
    private static final int MATRIX_COMPONENTS = 16;
    private static final int MATRIX_COLUMN_BYTES = 4 * BYTES_PER_COMPONENT;
    private static final int NO_MEMBER = -1;
    private static final int NOTHING_WRITTEN_START = Integer.MAX_VALUE;
    private static final int NOTHING_WRITTEN_END = 0;

    private final ByteBuffer buffer = MemoryUtil.memCalloc(LumenFrameLayout.SIZE).order(ByteOrder.nativeOrder());
    private int dirtyStart;
    private int dirtyEnd = LumenFrameLayout.SIZE;

    public ByteBuffer buffer() {
        return this.buffer;
    }

    public boolean hasChanges() {
        return this.dirtyStart < this.dirtyEnd;
    }

    public int dirtyStart() {
        return this.dirtyStart;
    }

    public int dirtyEnd() {
        return this.dirtyEnd;
    }

    public void markUploaded() {
        this.dirtyStart = NOTHING_WRITTEN_START;
        this.dirtyEnd = NOTHING_WRITTEN_END;
    }

    public void mat4(String name, Matrix4fc value) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            mat4At(offset, value);
        }
    }

    public void vec4(String name, float x, float y, float z, float w) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            vec4At(offset, x, y, z, w);
        }
    }

    public void vec4Element(String name, int index, float x, float y, float z, float w) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            vec4At(offset + index * LumenFrameLayout.VEC4_ARRAY_STRIDE, x, y, z, w);
        }
    }

    public void vec3(String name, float x, float y, float z) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            vec3At(offset, x, y, z);
        }
    }

    public void vec2(String name, float x, float y) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER && (putFloat(offset, x) | putFloat(offset + BYTES_PER_COMPONENT, y))) {
            markWritten(offset, 2);
        }
    }

    public void ivec2(String name, int x, int y) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            ivec2At(offset, x, y);
        }
    }

    public void ivec3(String name, int x, int y, int z) {
        int offset = offsetOf(name);
        boolean changed = offset != NO_MEMBER && (putInt(offset, x) | putInt(offset + BYTES_PER_COMPONENT, y)
                | putInt(offset + 2 * BYTES_PER_COMPONENT, z));
        if (changed) {
            markWritten(offset, 3);
        }
    }

    public void ivec4(String name, int x, int y, int z, int w) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            ivec4At(offset, x, y, z, w);
        }
    }

    public void scalar(String name, float value) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            scalarAt(offset, value);
        }
    }

    public void integer(String name, int value) {
        int offset = offsetOf(name);
        if (offset != NO_MEMBER) {
            integerAt(offset, value);
        }
    }

    public void flag(String name, boolean value) {
        this.integer(name, value ? 1 : 0);
    }

    public void mat4At(int offset, Matrix4fc value) {
        if (!mat4Equals(offset, value)) {
            value.get(offset, this.buffer);
            markWritten(offset, MATRIX_COMPONENTS);
        }
    }

    public boolean mat4Equals(int offset, Matrix4fc value) {
        return columnEquals(offset, value.m00(), value.m01(), value.m02(), value.m03())
                && columnEquals(offset + MATRIX_COLUMN_BYTES, value.m10(), value.m11(), value.m12(), value.m13())
                && columnEquals(offset + 2 * MATRIX_COLUMN_BYTES, value.m20(), value.m21(), value.m22(), value.m23())
                && columnEquals(offset + 3 * MATRIX_COLUMN_BYTES, value.m30(), value.m31(), value.m32(), value.m33());
    }

    public void vec4At(int offset, float x, float y, float z, float w) {
        boolean changed = putFloat(offset, x) | putFloat(offset + BYTES_PER_COMPONENT, y)
                | putFloat(offset + 2 * BYTES_PER_COMPONENT, z) | putFloat(offset + 3 * BYTES_PER_COMPONENT, w);
        if (changed) {
            markWritten(offset, 4);
        }
    }

    public void vec3At(int offset, float x, float y, float z) {
        boolean changed = putFloat(offset, x) | putFloat(offset + BYTES_PER_COMPONENT, y)
                | putFloat(offset + 2 * BYTES_PER_COMPONENT, z);
        if (changed) {
            markWritten(offset, 3);
        }
    }

    public void ivec2At(int offset, int x, int y) {
        if (putInt(offset, x) | putInt(offset + BYTES_PER_COMPONENT, y)) {
            markWritten(offset, 2);
        }
    }

    public void ivec4At(int offset, int x, int y, int z, int w) {
        boolean changed = putInt(offset, x) | putInt(offset + BYTES_PER_COMPONENT, y)
                | putInt(offset + 2 * BYTES_PER_COMPONENT, z) | putInt(offset + 3 * BYTES_PER_COMPONENT, w);
        if (changed) {
            markWritten(offset, 4);
        }
    }

    public void scalarAt(int offset, float value) {
        if (putFloat(offset, value)) {
            markWritten(offset, 1);
        }
    }

    public void integerAt(int offset, int value) {
        if (putInt(offset, value)) {
            markWritten(offset, 1);
        }
    }

    public float scalarAt(int offset) {
        return this.buffer.getFloat(offset);
    }

    public float[] read(String name) {
        LumenFrameLayout.Member member = LumenFrameLayout.member(name);
        if (member == null) {
            return null;
        }
        float[] values = new float[componentCount(member.type())];
        readInto(member, values);
        return values;
    }

    public void readInto(LumenFrameLayout.Member member, float[] target) {
        int offset = member.offset();
        int count = Math.min(target.length, componentCount(member.type()));
        boolean isInteger = isInteger(member.type());
        for (int i = 0; i < count; i++) {
            int componentOffset = offset + i * BYTES_PER_COMPONENT;
            target[i] = isInteger ? this.buffer.getInt(componentOffset) : this.buffer.getFloat(componentOffset);
        }
    }

    public static int componentCount(LumenFrameLayout.Type type) {
        return switch (type) {
            case MAT4 -> MATRIX_COMPONENTS;
            case VEC4, IVEC4 -> 4;
            case VEC3, IVEC3 -> 3;
            case VEC2, IVEC2 -> 2;
            case FLOAT, INT -> 1;
        };
    }

    @Override
    public void close() {
        MemoryUtil.memFree(this.buffer);
    }

    private static int offsetOf(String name) {
        LumenFrameLayout.Member member = LumenFrameLayout.member(name);
        return member == null ? NO_MEMBER : member.offset();
    }

    private static boolean isInteger(LumenFrameLayout.Type type) {
        return type == LumenFrameLayout.Type.INT || type == LumenFrameLayout.Type.IVEC2
                || type == LumenFrameLayout.Type.IVEC3 || type == LumenFrameLayout.Type.IVEC4;
    }

    private void markWritten(int offset, int componentCount) {
        this.dirtyStart = Math.min(this.dirtyStart, offset);
        this.dirtyEnd = Math.max(this.dirtyEnd, offset + componentCount * BYTES_PER_COMPONENT);
    }

    private boolean putFloat(int offset, float value) {
        return putInt(offset, Float.floatToRawIntBits(value));
    }

    private boolean putInt(int offset, int value) {
        if (this.buffer.getInt(offset) == value) {
            return false;
        }
        this.buffer.putInt(offset, value);
        return true;
    }

    private boolean columnEquals(int offset, float x, float y, float z, float w) {
        return sameBits(offset, x) && sameBits(offset + BYTES_PER_COMPONENT, y)
                && sameBits(offset + 2 * BYTES_PER_COMPONENT, z) && sameBits(offset + 3 * BYTES_PER_COMPONENT, w);
    }

    private boolean sameBits(int offset, float value) {
        return this.buffer.getInt(offset) == Float.floatToRawIntBits(value);
    }
}

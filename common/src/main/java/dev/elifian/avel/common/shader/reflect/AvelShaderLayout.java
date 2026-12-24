package dev.elifian.avel.common.shader.reflect;

import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.List;

/**
 * GLSL buffer memory layouts (GLSL 4.60 specification, section 7.6.2.2). Matrices are column-major; {@code bool} takes four
 * bytes. {@code STD140} rounds the alignment of arrays, matrix columns and structs up to 16 bytes, {@code STD430} does not.
 * All sizes and offsets are in bytes.
 */
public enum AvelShaderLayout {
    STD140,
    STD430;

    private static final int VEC4_ALIGNMENT = 16;

    /**
     * Lays out block members in order, padding the block like a struct of the same members. A runtime-sized array, allowed
     * only last, adds nothing to the block size.
     */
    public AvelShaderBufferLayout layout(List<AvelShaderType.Field> fields) {
        List<AvelShaderBufferLayout.Member> members = new ArrayList<>(fields.size());
        int offset = 0;
        int alignment = 4;
        for (int i = 0; i < fields.size(); i++) {
            AvelShaderType.Field field = fields.get(i);
            if (field.type() instanceof Array array && array.isRuntimeSized() && i != fields.size() - 1) {
                throw new IllegalArgumentException("Runtime-sized member " + field.name() + " must be the last member");
            }
            int memberAlignment = this.alignment(field.type());
            offset = roundUp(offset, memberAlignment);
            alignment = Math.max(alignment, memberAlignment);
            AvelShaderBufferLayout.Member member = this.member(field.name(), field.type(), offset);
            members.add(member);
            offset += member.size();
        }
        if (this == STD140) alignment = roundUp(alignment, VEC4_ALIGNMENT);
        return new AvelShaderBufferLayout(this, roundUp(offset, alignment), alignment, members);
    }

    public int alignment(AvelShaderType type) {
        if (type instanceof Numeric numeric) return numeric.isMatrix() ? this.matrixStride(numeric) : vectorAlignment(numeric.rows());
        if (type instanceof Array array) return this.elementAlignment(array.element());
        if (type instanceof Struct struct) {
            int alignment = 4;
            for (AvelShaderType.Field field : struct.fields()) alignment = Math.max(alignment, this.alignment(field.type()));
            return this == STD140 ? roundUp(alignment, VEC4_ALIGNMENT) : alignment;
        }
        throw new IllegalArgumentException(type + " cannot be stored in a buffer");
    }

    /** Returns the bytes a value of {@code type} occupies, rounded up to its alignment for arrays and structs; 0 for a runtime-sized array. */
    public int size(AvelShaderType type) {
        if (type instanceof Numeric numeric) return numeric.isMatrix() ? numeric.columns() * this.matrixStride(numeric) : 4 * numeric.rows();
        if (type instanceof Array array) return array.length() * this.arrayStride(array);
        if (type instanceof Struct struct) {
            int offset = 0;
            for (AvelShaderType.Field field : struct.fields()) offset = roundUp(offset, this.alignment(field.type())) + this.size(field.type());
            return roundUp(offset, this.alignment(struct));
        }
        throw new IllegalArgumentException(type + " cannot be stored in a buffer");
    }

    public int arrayStride(Array array) {
        return roundUp(this.size(array.element()), this.elementAlignment(array.element()));
    }

    /** Returns the distance between the columns of a column-major matrix. */
    public int matrixStride(Numeric matrix) {
        int alignment = vectorAlignment(matrix.rows());
        return this == STD140 ? roundUp(alignment, VEC4_ALIGNMENT) : alignment;
    }

    private AvelShaderBufferLayout.Member member(String name, AvelShaderType type, int offset) {
        int arrayStride = type instanceof Array array ? this.arrayStride(array) : 0;
        AvelShaderType element = type;
        while (element instanceof Array array) element = array.element();
        int matrixStride = element instanceof Numeric numeric && numeric.isMatrix() ? this.matrixStride(numeric) : 0;
        List<AvelShaderBufferLayout.Member> members = new ArrayList<>();
        if (element instanceof Struct struct) {
            int memberOffset = 0;
            for (AvelShaderType.Field field : struct.fields()) {
                memberOffset = roundUp(memberOffset, this.alignment(field.type()));
                AvelShaderBufferLayout.Member member = this.member(field.name(), field.type(), memberOffset);
                members.add(member);
                memberOffset += member.size();
            }
        }
        return new AvelShaderBufferLayout.Member(name, type, offset, this.size(type), arrayStride, matrixStride, members);
    }

    private int elementAlignment(AvelShaderType element) {
        int alignment = this.alignment(element);
        return this == STD140 ? roundUp(alignment, VEC4_ALIGNMENT) : alignment;
    }

    private static int vectorAlignment(int components) {
        return components == 1 ? 4 : components == 2 ? 8 : 16;
    }

    private static int roundUp(int value, int alignment) {
        return (value + alignment - 1) / alignment * alignment;
    }
}

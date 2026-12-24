package dev.elifian.avel.common.shader.reflect;

import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.List;

/**
 * The memory layout of a uniform or storage block. {@code size} is the byte size without a trailing runtime-sized array,
 * whose per-element size is that member's {@code arrayStride}.
 */
public record AvelShaderBufferLayout(AvelShaderLayout rules, int size, int alignment, List<Member> members) {
    public AvelShaderBufferLayout {
        members = List.copyOf(members);
    }

    public Member member(String name) {
        for (Member member : this.members) {
            if (member.name().equals(name)) return member;
        }
        throw new IllegalArgumentException("No member " + name);
    }

    /**
     * One member. {@code offset} counts from the start of the enclosing block or struct; {@code arrayStride} is 0 unless the
     * member is an array, {@code matrixStride} 0 unless it is a matrix or an array of them. A struct member, or an array of
     * structs, lists the struct's fields in {@code members} with offsets from the start of one struct.
     */
    public record Member(String name, AvelShaderType type, int offset, int size, int arrayStride, int matrixStride, List<Member> members) {
        public Member {
            members = List.copyOf(members);
        }

        public Member member(String name) {
            for (Member member : this.members) {
                if (member.name().equals(name)) return member;
            }
            throw new IllegalArgumentException("No member " + name);
        }
    }
}

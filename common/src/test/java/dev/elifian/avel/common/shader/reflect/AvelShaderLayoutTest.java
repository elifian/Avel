package dev.elifian.avel.common.shader.reflect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Field;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.List;
import org.junit.jupiter.api.Test;

final class AvelShaderLayoutTest {
    private static final Numeric FLOAT = Numeric.scalar(Scalar.FLOAT);
    private static final Numeric VEC2 = Numeric.vector(Scalar.FLOAT, 2);
    private static final Numeric VEC3 = Numeric.vector(Scalar.FLOAT, 3);
    private static final Numeric VEC4 = Numeric.vector(Scalar.FLOAT, 4);

    private static AvelShaderBufferLayout layout(AvelShaderLayout rules, Field... fields) {
        return rules.layout(List.of(fields));
    }

    @Test
    void floatAfterVec3FillsItsPaddingInBothLayouts() {
        for (AvelShaderLayout rules : AvelShaderLayout.values()) {
            AvelShaderBufferLayout block = layout(rules, new Field("direction", VEC3), new Field("strength", FLOAT), new Field("tint", VEC4));
            assertEquals(12, block.member("strength").offset(), rules.name());
            assertEquals(16, block.member("tint").offset(), rules.name());
            assertEquals(32, block.size(), rules.name());
        }
    }

    @Test
    void std140PadsScalarArrayElementsToVec4() {
        AvelShaderBufferLayout std140 = layout(AvelShaderLayout.STD140, new Field("weights", new Array(FLOAT, 3)), new Field("after", FLOAT));
        assertEquals(16, std140.member("weights").arrayStride());
        assertEquals(48, std140.member("after").offset());
        AvelShaderBufferLayout std430 = layout(AvelShaderLayout.STD430, new Field("weights", new Array(FLOAT, 3)), new Field("after", FLOAT));
        assertEquals(4, std430.member("weights").arrayStride());
        assertEquals(12, std430.member("after").offset());
        assertEquals(16, std430.size());
    }

    @Test
    void vec3ArraysUseSixteenByteStridesInBothLayouts() {
        for (AvelShaderLayout rules : AvelShaderLayout.values()) {
            assertEquals(16, layout(rules, new Field("points", new Array(VEC3, 4))).member("points").arrayStride(), rules.name());
        }
        assertEquals(8, layout(AvelShaderLayout.STD430, new Field("points", new Array(VEC2, 4))).member("points").arrayStride());
        assertEquals(16, layout(AvelShaderLayout.STD140, new Field("points", new Array(VEC2, 4))).member("points").arrayStride());
    }

    @Test
    void matricesAreColumnArrays() {
        Numeric mat3 = Numeric.matrix(3, 3);
        Numeric mat2 = Numeric.matrix(2, 2);
        Numeric mat4x2 = Numeric.matrix(4, 2);
        AvelShaderBufferLayout std140 = layout(AvelShaderLayout.STD140, new Field("normal", mat3), new Field("rotation", mat2), new Field("wide", mat4x2), new Field("after", FLOAT));
        assertEquals(16, std140.member("normal").matrixStride());
        assertEquals(48, std140.member("rotation").offset());
        assertEquals(16, std140.member("rotation").matrixStride());
        assertEquals(80, std140.member("wide").offset());
        assertEquals(144, std140.member("after").offset());
        AvelShaderBufferLayout std430 = layout(AvelShaderLayout.STD430, new Field("normal", mat3), new Field("rotation", mat2), new Field("wide", mat4x2), new Field("after", FLOAT));
        assertEquals(48, std430.member("rotation").offset());
        assertEquals(8, std430.member("rotation").matrixStride());
        assertEquals(64, std430.member("wide").offset());
        assertEquals(96, std430.member("after").offset());
    }

    @Test
    void matrixArraysReportBothStrides() {
        AvelShaderBufferLayout.Member bones = layout(AvelShaderLayout.STD430, new Field("bones", new Array(Numeric.matrix(4, 4), 2))).member("bones");
        assertEquals(64, bones.arrayStride());
        assertEquals(16, bones.matrixStride());
        assertEquals(128, bones.size());
    }

    @Test
    void structsAlignToTheirWidestMemberAndRoundInStd140() {
        Struct light = new Struct("pack", "Light", List.of(new Field("position", VEC2), new Field("radius", FLOAT)), List.of());
        AvelShaderBufferLayout std140 = layout(AvelShaderLayout.STD140, new Field("count", FLOAT), new Field("lights", new Array(light, 2)), new Field("after", FLOAT));
        AvelShaderBufferLayout.Member lights = std140.member("lights");
        assertEquals(16, lights.offset());
        assertEquals(16, lights.arrayStride());
        assertEquals(8, lights.member("radius").offset());
        assertEquals(48, std140.member("after").offset());
        AvelShaderBufferLayout std430 = layout(AvelShaderLayout.STD430, new Field("count", FLOAT), new Field("lights", new Array(light, 2)), new Field("after", FLOAT));
        assertEquals(8, std430.member("lights").offset());
        assertEquals(16, std430.member("lights").arrayStride());
        assertEquals(40, std430.member("after").offset());
    }

    @Test
    void runtimeArrayAddsNothingToTheBlockSizeAndMustBeLast() {
        AvelShaderBufferLayout particles = layout(AvelShaderLayout.STD430, new Field("count", Numeric.scalar(Scalar.UINT)), new Field("positions", new Array(VEC4, 0)));
        assertEquals(16, particles.member("positions").offset());
        assertEquals(16, particles.member("positions").arrayStride());
        assertEquals(16, particles.size());
        assertThrows(IllegalArgumentException.class, () -> layout(AvelShaderLayout.STD430, new Field("positions", new Array(VEC4, 0)), new Field("count", FLOAT)));
    }

    @Test
    void boolsTakeFourBytes() {
        AvelShaderType bool = Numeric.scalar(Scalar.BOOL);
        AvelShaderBufferLayout block = layout(AvelShaderLayout.STD140, new Field("enabled", bool), new Field("flags", Numeric.vector(Scalar.BOOL, 2)));
        assertEquals(8, block.member("flags").offset());
        assertEquals(16, block.size());
    }
}

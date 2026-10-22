package dev.elifian.avel.common.runtime.texture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class AvelRawTextureTest {
    @Test
    void parseVolume() {
        AvelRawTexture volume = AvelRawTexture.parse("textures/lut.bin TEXTURE_3D RGBA8 4 2 3 RGBA UNSIGNED_BYTE");
        assertEquals("textures/lut.bin", volume.path());
        assertEquals(3, volume.dimensions());
        assertEquals(ChaosGpuTextureFormat.RGBA8, volume.format());
        assertEquals(4, volume.width());
        assertEquals(2, volume.height());
        assertEquals(3, volume.depth());
        assertEquals(96, volume.sourceBytes());
    }

    @Test
    void parseLowercaseLine() {
        AvelRawTexture line = AvelRawTexture.parse("/curve.bin gl_texture_1d gl_r32f 16 gl_red gl_float");
        assertEquals(1, line.dimensions());
        assertEquals(ChaosGpuTextureFormat.R32F, line.format());
        assertEquals(16, line.width());
        assertEquals(1, line.height());
        assertEquals(1, line.depth());
    }

    @Test
    void parseRejectsDeclarations() {
        assertThrows(IllegalArgumentException.class, () -> AvelRawTexture.parse("a.bin TEXTURE_2D RGBA8 4 4 4 RGBA UNSIGNED_BYTE"));
        assertThrows(IllegalArgumentException.class, () -> AvelRawTexture.parse("a.bin TEXTURE_CUBE_MAP RGBA8 4 4 RGBA UNSIGNED_BYTE"));
        assertThrows(IllegalArgumentException.class, () -> AvelRawTexture.parse("a.bin TEXTURE_2D DEPTH_COMPONENT32F 4 4 RED FLOAT"));
        assertThrows(IllegalArgumentException.class, () -> AvelRawTexture.parse("a.bin TEXTURE_2D RGBA8 0 4 RGBA UNSIGNED_BYTE"));
        assertThrows(IllegalArgumentException.class, () -> AvelRawTexture.parse("a.bin TEXTURE_2D R32UI 4 4 RED UNSIGNED_INT"));
        assertThrows(IllegalArgumentException.class, () -> AvelRawTexture.parse("a.bin TEXTURE_2D RGBA8 4 4 RGBA_INTEGER UNSIGNED_BYTE"));
    }

    @Test
    void rgbGetsOpaqueAlpha() {
        AvelRawTexture raw = AvelRawTexture.parse("a.bin TEXTURE_2D RGBA8 2 1 RGB UNSIGNED_BYTE");
        ByteBuffer converted = raw.convert(new byte[] { 10, 20, 30, 40, 50, 60 });
        byte[] texels = new byte[8];
        converted.get(texels);
        assertEquals("[10, 20, 30, -1, 40, 50, 60, -1]", Arrays.toString(texels));
    }

    @Test
    void bgraSwizzles() {
        AvelRawTexture raw = AvelRawTexture.parse("a.bin TEXTURE_1D RGBA8 1 BGRA UNSIGNED_BYTE");
        ByteBuffer converted = raw.convert(new byte[] { 1, 2, 3, 4 });
        assertEquals(3, converted.get(0));
        assertEquals(2, converted.get(1));
        assertEquals(1, converted.get(2));
        assertEquals(4, converted.get(3));
    }

    @Test
    void floatToHalf() {
        AvelRawTexture raw = AvelRawTexture.parse("a.bin TEXTURE_2D RG16F 1 1 RG FLOAT");
        ByteBuffer source = ByteBuffer.allocate(8)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putFloat(1.0f)
                .putFloat(-2.5f);
        ByteBuffer converted = raw.convert(source.array()).order(ByteOrder.nativeOrder());
        assertEquals((short) 0x3C00, converted.getShort(0));
        assertEquals((short) 0xC100, converted.getShort(2));
    }

    @Test
    void shortNormalizesToFloat() {
        AvelRawTexture raw = AvelRawTexture.parse("a.bin TEXTURE_3D R32F 1 1 2 RED UNSIGNED_SHORT");
        ByteBuffer converted = raw.convert(new byte[] { (byte) 0xFF, (byte) 0xFF, 0, 0 }).order(ByteOrder.nativeOrder());
        assertEquals(1.0f, converted.getFloat(0));
        assertEquals(0.0f, converted.getFloat(4));
    }

    @Test
    void convertRejectsShortFile() {
        AvelRawTexture raw = AvelRawTexture.parse("a.bin TEXTURE_2D RGBA8 2 2 RGBA UNSIGNED_BYTE");
        assertThrows(IllegalArgumentException.class, () -> raw.convert(new byte[15]));
    }

    @Test
    void halfFloatBits() {
        assertEquals(0x3C00, AvelHalfFloat.fromFloat(1.0f));
        assertEquals(0xBC00, AvelHalfFloat.fromFloat(-1.0f));
        assertEquals(0x7BFF, AvelHalfFloat.fromFloat(65504.0f));
        assertEquals(0x0001, AvelHalfFloat.fromFloat(5.9604645e-8f));
        assertEquals(0.5f, AvelHalfFloat.toFloat(0x3800));
    }
}

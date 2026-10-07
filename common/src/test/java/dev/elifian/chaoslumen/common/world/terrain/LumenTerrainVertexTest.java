package dev.elifian.chaoslumen.common.world.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LumenTerrainVertexTest {
    @Test
    void flatTop() {
        LumenTerrainVertex quad = fluidTop(0.875f, 0.875f, 0.875f, 0.875f);
        assertEquals(0x00007F00, quad.packedNormal());
        assertEquals(0x7F00007F, quad.packedTangent());
    }

    @Test
    void slopedTop() {
        LumenTerrainVertex quad = fluidTop(0.875f, 0.875f, 0.375f, 0.375f);
        assertEquals(0x00007239, quad.packedNormal());
        assertEquals(0x7F00C772, quad.packedTangent());
    }

    @Test
    void reversedTop() {
        LumenTerrainVertex quad = new LumenTerrainVertex();
        quad.setCorner(0, 1.0f, 0.875f, 0.0f, 1.0f, 0.0f, 0L);
        quad.setCorner(1, 1.0f, 0.875f, 1.0f, 1.0f, 1.0f, 0L);
        quad.setCorner(2, 0.0f, 0.875f, 1.0f, 0.0f, 1.0f, 0L);
        quad.setCorner(3, 0.0f, 0.875f, 0.0f, 0.0f, 0.0f, 0L);
        quad.deriveQuadAttributes();
        assertEquals(0x00008100, quad.packedNormal());
    }

    @Test
    void bottomFace() {
        LumenTerrainVertex quad = new LumenTerrainVertex();
        quad.setCorner(0, 0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0L);
        quad.setCorner(1, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0L);
        quad.setCorner(2, 1.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0L);
        quad.setCorner(3, 1.0f, 0.0f, 1.0f, 1.0f, 1.0f, 0L);
        quad.deriveQuadAttributes();
        assertEquals(0x00008100, quad.packedNormal());
        assertEquals(0x8100007F, quad.packedTangent());
    }

    @Test
    void northSide() {
        LumenTerrainVertex quad = new LumenTerrainVertex();
        quad.setCorner(0, 0.0f, 0.875f, 0.0f, 0.0f, 0.0625f, 0L);
        quad.setCorner(1, 1.0f, 0.875f, 0.0f, 0.5f, 0.0625f, 0L);
        quad.setCorner(2, 1.0f, 0.0f, 0.0f, 0.5f, 0.5f, 0L);
        quad.setCorner(3, 0.0f, 0.0f, 0.0f, 0.0f, 0.5f, 0L);
        quad.deriveQuadAttributes();
        assertEquals(0x00810000, quad.packedNormal());
        assertEquals(0x8100007F, quad.packedTangent());
    }

    @Test
    void stampRoundTrip() {
        long stamp = LumenTerrainVertex.packStamp(0x12, 0x34);
        assertEquals(0x12, LumenTerrainVertex.entityAttributeOf(stamp));
        assertEquals(0x34, LumenTerrainVertex.blockOf(stamp));
        assertEquals(-1, LumenTerrainVertex.blockOf(LumenTerrainVertex.packStamp(1, -1)));
        assertEquals(1, LumenTerrainVertex.entityAttributeOf(LumenTerrainVertex.packStamp(1, -1)));
    }

    @Test
    void entityAttributeFields() {
        assertEquals(5, LumenTerrainVertex.blockStateIdOf(12));
        assertFalse(LumenTerrainVertex.isFluid(12));
        assertEquals(5, LumenTerrainVertex.blockStateIdOf(13));
        assertTrue(LumenTerrainVertex.isFluid(13));
    }

    private static LumenTerrainVertex fluidTop(float heightAtX0Z0, float heightAtX0Z1, float heightAtX1Z1, float heightAtX1Z0) {
        LumenTerrainVertex quad = new LumenTerrainVertex();
        quad.setCorner(0, 0.0f, heightAtX0Z0, 0.0f, 0.0f, 0.0f, 0L);
        quad.setCorner(1, 0.0f, heightAtX0Z1, 1.0f, 0.0f, 1.0f, 0L);
        quad.setCorner(2, 1.0f, heightAtX1Z1, 1.0f, 1.0f, 1.0f, 0L);
        quad.setCorner(3, 1.0f, heightAtX1Z0, 0.0f, 1.0f, 0.0f, 0L);
        quad.deriveQuadAttributes();
        return quad;
    }
}

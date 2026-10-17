package dev.elifian.avel.common.world.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AvelTerrainVertexTest {
    @Test
    void flatTop() {
        AvelTerrainVertex quad = fluidTop(0.875f, 0.875f, 0.875f, 0.875f);
        assertEquals(0x00007F00, quad.packedNormal());
        assertEquals(0x7F00007F, quad.packedTangent());
    }

    @Test
    void slopedTop() {
        AvelTerrainVertex quad = fluidTop(0.875f, 0.875f, 0.375f, 0.375f);
        assertEquals(0x00007239, quad.packedNormal());
        assertEquals(0x7F00C772, quad.packedTangent());
    }

    @Test
    void reversedTop() {
        AvelTerrainVertex quad = new AvelTerrainVertex();
        quad.setCorner(0, 1.0f, 0.875f, 0.0f, 1.0f, 0.0f, 0L);
        quad.setCorner(1, 1.0f, 0.875f, 1.0f, 1.0f, 1.0f, 0L);
        quad.setCorner(2, 0.0f, 0.875f, 1.0f, 0.0f, 1.0f, 0L);
        quad.setCorner(3, 0.0f, 0.875f, 0.0f, 0.0f, 0.0f, 0L);
        quad.deriveQuadAttributes();
        assertEquals(0x00008100, quad.packedNormal());
    }

    @Test
    void bottomFace() {
        AvelTerrainVertex quad = new AvelTerrainVertex();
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
        AvelTerrainVertex quad = new AvelTerrainVertex();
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
        long stamp = AvelTerrainVertex.packStamp(0x12, 0x34);
        assertEquals(0x12, AvelTerrainVertex.entityAttributeOf(stamp));
        assertEquals(0x34, AvelTerrainVertex.blockOf(stamp));
        assertEquals(-1, AvelTerrainVertex.blockOf(AvelTerrainVertex.packStamp(1, -1)));
        assertEquals(1, AvelTerrainVertex.entityAttributeOf(AvelTerrainVertex.packStamp(1, -1)));
    }

    @Test
    void entityAttributeFields() {
        assertEquals(5, AvelTerrainVertex.blockStateIdOf(12));
        assertFalse(AvelTerrainVertex.isFluid(12));
        assertEquals(5, AvelTerrainVertex.blockStateIdOf(13));
        assertTrue(AvelTerrainVertex.isFluid(13));
    }

    private static AvelTerrainVertex fluidTop(float heightAtX0Z0, float heightAtX0Z1, float heightAtX1Z1, float heightAtX1Z0) {
        AvelTerrainVertex quad = new AvelTerrainVertex();
        quad.setCorner(0, 0.0f, heightAtX0Z0, 0.0f, 0.0f, 0.0f, 0L);
        quad.setCorner(1, 0.0f, heightAtX0Z1, 1.0f, 0.0f, 1.0f, 0L);
        quad.setCorner(2, 1.0f, heightAtX1Z1, 1.0f, 1.0f, 1.0f, 0L);
        quad.setCorner(3, 1.0f, heightAtX1Z0, 0.0f, 1.0f, 0.0f, 0L);
        quad.deriveQuadAttributes();
        return quad;
    }
}

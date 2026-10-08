package dev.elifian.chaoslumen.common.compat.sodium.vertex;

import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
import java.util.List;
import org.lwjgl.opengl.GL11C;

public final class LumenChunkVertexLayout {
    public static final int CORNERS_PER_QUAD = 4;

    public static final int COMPACT_VERTEX_BYTES = 20;
    public static final int COMPACT_ATTRIBUTE_COUNT = 4;
    public static final int POSITION_OFFSET = 0;
    public static final int COLOR_OFFSET = 8;
    public static final int TEXTURE_OFFSET = 12;
    public static final int LIGHT_OFFSET = 16;

    public static final int TERRAIN_ATTRIBUTES_OFFSET = COMPACT_VERTEX_BYTES;
    public static final int STRIDE = COMPACT_VERTEX_BYTES + LumenTerrainVertex.EXTRA_BYTES;

    public static final List<TerrainAttribute> TERRAIN_ATTRIBUTES = List.of(
            terrainAttribute("LUMEN_ENTITY", ComponentType.UNSIGNED_INT, 1, Interpretation.INTEGER,
                    LumenTerrainVertex.ENTITY_OFFSET),
            terrainAttribute("LUMEN_MID_TEX", ComponentType.UNSIGNED_SHORT, 2, Interpretation.NORMALIZED_FLOAT,
                    LumenTerrainVertex.MID_TEX_OFFSET),
            terrainAttribute("LUMEN_TANGENT", ComponentType.BYTE, 4, Interpretation.NORMALIZED_FLOAT,
                    LumenTerrainVertex.TANGENT_OFFSET),
            terrainAttribute("LUMEN_NORMAL", ComponentType.BYTE, 4, Interpretation.NORMALIZED_FLOAT,
                    LumenTerrainVertex.NORMAL_OFFSET),
            terrainAttribute("LUMEN_MID_BLOCK", ComponentType.BYTE, 4, Interpretation.FLOAT,
                    LumenTerrainVertex.MID_BLOCK_OFFSET));

    private LumenChunkVertexLayout() {
    }

    private static TerrainAttribute terrainAttribute(String name, ComponentType componentType, int componentCount,
            Interpretation interpretation, int offsetInTerrainBytes) {
        int offsetInVertex = TERRAIN_ATTRIBUTES_OFFSET + offsetInTerrainBytes;
        return new TerrainAttribute(name, componentType, componentCount, interpretation, offsetInVertex);
    }

    public enum ComponentType {
        UNSIGNED_INT(GL11C.GL_UNSIGNED_INT, Integer.BYTES),
        UNSIGNED_SHORT(GL11C.GL_UNSIGNED_SHORT, Short.BYTES),
        UNSIGNED_BYTE(GL11C.GL_UNSIGNED_BYTE, Byte.BYTES),
        BYTE(GL11C.GL_BYTE, Byte.BYTES);

        private final int glType;
        private final int sizeBytes;

        ComponentType(int glType, int sizeBytes) {
            this.glType = glType;
            this.sizeBytes = sizeBytes;
        }

        public int glType() {
            return this.glType;
        }

        public int sizeBytes() {
            return this.sizeBytes;
        }
    }

    public enum Interpretation {
        INTEGER,
        NORMALIZED_FLOAT,
        FLOAT;

        public boolean isInteger() {
            return this == INTEGER;
        }

        public boolean isNormalized() {
            return this == NORMALIZED_FLOAT;
        }
    }

    public record TerrainAttribute(String name, ComponentType componentType, int componentCount,
            Interpretation interpretation, int offsetInVertex) {
    }
}

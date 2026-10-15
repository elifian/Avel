package dev.elifian.chaoslumen.common.runtime.pass;

import dev.elifian.chaoslumen.common.world.LumenRuntime.SkyObject;
import dev.elifian.chaoslumen.common.world.LumenRuntime.TerrainLayer;

public enum LumenRenderStage {
    NONE(0),
    SKY(1),
    SUNSET(2),
    SUN(4),
    MOON(5),
    STARS(6),
    VOID(7),
    TERRAIN_SOLID(8),
    TERRAIN_CUTOUT_MIPPED(9),
    TERRAIN_CUTOUT(10),
    ENTITIES(11),
    BLOCK_ENTITIES(12),
    DESTROY(13),
    HAND_SOLID(16),
    TERRAIN_TRANSLUCENT(17),
    TRIPWIRE(18),
    PARTICLES(19),
    CLOUDS(20),
    RAIN_SNOW(21),
    WORLD_BORDER(22),
    HAND_TRANSLUCENT(23);

    private final int macroValue;

    LumenRenderStage(int macroValue) {
        this.macroValue = macroValue;
    }

    public int macroValue() {
        return this.macroValue;
    }

    static LumenRenderStage forTerrainLayer(TerrainLayer layer) {
        return switch (layer) {
            case SOLID -> TERRAIN_SOLID;
            case CUTOUT_MIPPED -> TERRAIN_CUTOUT_MIPPED;
            case CUTOUT -> TERRAIN_CUTOUT;
            case TRANSLUCENT -> TERRAIN_TRANSLUCENT;
            case TRIPWIRE -> TRIPWIRE;
        };
    }

    static LumenRenderStage forSkyObject(SkyObject object) {
        if (object == null) {
            return SKY;
        }
        return switch (object) {
            case SUN -> SUN;
            case MOON -> MOON;
            case STARS -> STARS;
            case SUNSET -> SUNSET;
            case VOID_DISC -> VOID;
            default -> SKY;
        };
    }

    public static LumenRenderStage forVanillaShader(String shaderName, LumenRenderStage otherShaderStage) {
        return switch (shaderName) {
            case "rendertype_solid" -> TERRAIN_SOLID;
            case "rendertype_cutout_mipped" -> TERRAIN_CUTOUT_MIPPED;
            case "rendertype_cutout" -> TERRAIN_CUTOUT;
            case "rendertype_translucent" -> TERRAIN_TRANSLUCENT;
            case "rendertype_tripwire" -> TRIPWIRE;
            default -> otherShaderStage;
        };
    }
}

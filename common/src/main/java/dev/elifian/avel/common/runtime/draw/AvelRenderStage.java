package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.runtime.host.AvelRuntime.SkyObject;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.shader.host.AvelRenderStages;

public enum AvelRenderStage {
    NONE,
    SKY,
    SUNSET,
    SUN,
    MOON,
    STARS,
    VOID,
    TERRAIN_SOLID,
    TERRAIN_CUTOUT_MIPPED,
    TERRAIN_CUTOUT,
    ENTITIES,
    BLOCK_ENTITIES,
    DESTROY,
    HAND_SOLID,
    TERRAIN_TRANSLUCENT,
    TRIPWIRE,
    PARTICLES,
    CLOUDS,
    RAIN_SNOW,
    WORLD_BORDER,
    HAND_TRANSLUCENT;

    private final int macroValue = AvelRenderStages.NAMES.indexOf(this.name());

    public int macroValue() {
        return this.macroValue;
    }

    public static AvelRenderStage forTerrainLayer(TerrainLayer layer) {
        return switch (layer) {
            case SOLID -> TERRAIN_SOLID;
            case CUTOUT_MIPPED -> TERRAIN_CUTOUT_MIPPED;
            case CUTOUT -> TERRAIN_CUTOUT;
            case TRANSLUCENT -> TERRAIN_TRANSLUCENT;
            case TRIPWIRE -> TRIPWIRE;
        };
    }

    public static AvelRenderStage forSkyObject(SkyObject object) {
        if (object == null) return SKY;
        return switch (object) {
            case SUN -> SUN;
            case MOON -> MOON;
            case STARS -> STARS;
            case SUNSET -> SUNSET;
            case VOID_DISC -> VOID;
            default -> SKY;
        };
    }

    public static AvelRenderStage forVanillaShader(String shaderName, AvelRenderStage otherShaderStage) {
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

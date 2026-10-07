package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.LumenAlphaTest;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;

public final class LumenVanillaShaderMap {
    private static final LumenProgramKind KEEP_VANILLA_SHADER = null;
    private static final LumenProgramFamily SCREEN_SPACE_OR_UNKNOWN_GEOMETRY = null;
    private static final String TRANSLUCENT_MARKER = "translucent";

    private LumenVanillaShaderMap() {
    }

    public static LumenProgramKind kind(String shader, LumenWorldPhase phase) {
        if (shader == null || phase == null) {
            return KEEP_VANILLA_SHADER;
        }
        return switch (phase) {
            case FRAME_END, FINAL, FRAME_BEGIN, COMPOSITE -> KEEP_VANILLA_SHADER;
            case SKY -> skyKind(shader);
            case CLOUDS -> cloudsKind(shader);
            case WEATHER -> weatherKind(shader, phase);
            case HAND, HAND_TRANSLUCENT -> handKind(shader, phase);
            case BLOCK_ENTITIES -> blockEntityKind(shader, phase);
            default -> kindByShaderName(shader, phase);
        };
    }

    public static LumenProgramKind kind(LumenProgramFamily family, LumenWorldPhase phase) {
        return switch (family) {
            case BASIC -> LumenProgramKind.GBUFFERS_BASIC;
            case LINES -> LumenProgramKind.GBUFFERS_LINE;
            case TEXTURED -> LumenProgramKind.GBUFFERS_TEXTURED;
            case TEXTURED_LIT -> LumenProgramKind.GBUFFERS_TEXTURED_LIT;
            case TERRAIN -> LumenProgramKind.GBUFFERS_TERRAIN;
            case DAMAGED_BLOCK -> LumenProgramKind.GBUFFERS_DAMAGEDBLOCK;
            case BLOCK -> LumenProgramKind.GBUFFERS_BLOCK;
            case BLOCK_TRANSLUCENT -> LumenProgramKind.GBUFFERS_BLOCK_TRANSLUCENT;
            case BEACON_BEAM -> LumenProgramKind.GBUFFERS_BEACONBEAM;
            case ENTITIES -> LumenProgramKind.GBUFFERS_ENTITIES;
            case ENTITIES_TRANSLUCENT -> LumenProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case ENTITIES_GLOWING -> LumenProgramKind.GBUFFERS_ENTITIES_GLOWING;
            case EYES -> LumenProgramKind.GBUFFERS_SPIDEREYES;
            case GLINT -> LumenProgramKind.GBUFFERS_ARMOR_GLINT;
            case ITEM -> LumenProgramKind.GBUFFERS_ITEM;
            case HAND -> handKindByTranslucency(phase == LumenWorldPhase.HAND_TRANSLUCENT);
            case PARTICLES -> LumenProgramKind.GBUFFERS_PARTICLES;
            case WATER -> LumenProgramKind.GBUFFERS_WATER;
            case WEATHER -> LumenProgramKind.GBUFFERS_WEATHER;
            case SKY_TEXTURED -> LumenProgramKind.GBUFFERS_SKYTEXTURED;
            case SKY_BASIC -> LumenProgramKind.GBUFFERS_SKYBASIC;
            case CLOUDS -> LumenProgramKind.GBUFFERS_CLOUDS;
        };
    }

    public static LumenProgramFamily family(LumenProgramKind kind) {
        if (kind == null) {
            return SCREEN_SPACE_OR_UNKNOWN_GEOMETRY;
        }
        return switch (kind) {
            case GBUFFERS_BASIC, GBUFFERS_LIGHTNING -> LumenProgramFamily.BASIC;
            case GBUFFERS_LINE -> LumenProgramFamily.LINES;
            case GBUFFERS_TEXTURED -> LumenProgramFamily.TEXTURED;
            case GBUFFERS_TEXTURED_LIT -> LumenProgramFamily.TEXTURED_LIT;
            case GBUFFERS_SKYBASIC -> LumenProgramFamily.SKY_BASIC;
            case GBUFFERS_SKYTEXTURED -> LumenProgramFamily.SKY_TEXTURED;
            case GBUFFERS_CLOUDS -> LumenProgramFamily.CLOUDS;
            case DH_TERRAIN, DH_SHADOW, GBUFFERS_TERRAIN, GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT_MIP,
                    GBUFFERS_TERRAIN_CUTOUT, SHADOW_SOLID, SHADOW_CUTOUT -> LumenProgramFamily.TERRAIN;
            case GBUFFERS_DAMAGEDBLOCK -> LumenProgramFamily.DAMAGED_BLOCK;
            case GBUFFERS_BLOCK, SHADOW_BLOCK -> LumenProgramFamily.BLOCK;
            case GBUFFERS_BLOCK_TRANSLUCENT -> LumenProgramFamily.BLOCK_TRANSLUCENT;
            case GBUFFERS_BEACONBEAM -> LumenProgramFamily.BEACON_BEAM;
            case GBUFFERS_ITEM -> LumenProgramFamily.ITEM;
            case GBUFFERS_ENTITIES, SHADOW_ENTITIES -> LumenProgramFamily.ENTITIES;
            case GBUFFERS_ENTITIES_TRANSLUCENT -> LumenProgramFamily.ENTITIES_TRANSLUCENT;
            case GBUFFERS_ENTITIES_GLOWING -> LumenProgramFamily.ENTITIES_GLOWING;
            case GBUFFERS_PARTICLES, GBUFFERS_PARTICLES_TRANSLUCENT -> LumenProgramFamily.PARTICLES;
            case GBUFFERS_ARMOR_GLINT -> LumenProgramFamily.GLINT;
            case GBUFFERS_SPIDEREYES -> LumenProgramFamily.EYES;
            case GBUFFERS_HAND, GBUFFERS_HAND_WATER -> LumenProgramFamily.HAND;
            case GBUFFERS_WEATHER -> LumenProgramFamily.WEATHER;
            case DH_WATER, GBUFFERS_WATER, SHADOW_WATER -> LumenProgramFamily.WATER;
            case SETUP, BEGIN, SHADOW, SHADOW_LIGHTNING, SHADOWCOMP, PREPARE, DEFERRED, COMPOSITE, FINAL ->
                    SCREEN_SPACE_OR_UNKNOWN_GEOMETRY;
        };
    }

    public static LumenProgramKind shadowKind(LumenProgramKind kind) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case GBUFFERS_TERRAIN_SOLID -> LumenProgramKind.SHADOW_SOLID;
            case GBUFFERS_TERRAIN_CUTOUT, GBUFFERS_TERRAIN_CUTOUT_MIP -> LumenProgramKind.SHADOW_CUTOUT;
            case GBUFFERS_WATER -> LumenProgramKind.SHADOW_WATER;
            case GBUFFERS_ENTITIES, GBUFFERS_ENTITIES_TRANSLUCENT, GBUFFERS_ENTITIES_GLOWING, GBUFFERS_SPIDEREYES,
                    GBUFFERS_ARMOR_GLINT, GBUFFERS_ITEM, GBUFFERS_BEACONBEAM -> LumenProgramKind.SHADOW_ENTITIES;
            case GBUFFERS_BLOCK, GBUFFERS_BLOCK_TRANSLUCENT -> LumenProgramKind.SHADOW_BLOCK;
            case GBUFFERS_LIGHTNING -> LumenProgramKind.SHADOW_LIGHTNING;
            default -> LumenProgramKind.SHADOW;
        };
    }

    public static LumenAlphaTest alphaTest(String shader, LumenWorldPhase phase, boolean isShadowPass) {
        if (shader == null) {
            return LumenAlphaTest.CUTOUT;
        }
        boolean isSky = phase == LumenWorldPhase.SKY && !isShadowPass;
        boolean isBlockEntities = phase == LumenWorldPhase.BLOCK_ENTITIES;
        return switch (shader) {
            case "position", "rendertype_lines", "rendertype_leash", "rendertype_lightning", "rendertype_beacon_beam" ->
                    LumenAlphaTest.OFF;
            case "position_color", "rendertype_outline" -> LumenAlphaTest.NON_ZERO;
            case "position_tex" -> isSky ? LumenAlphaTest.OFF : LumenAlphaTest.NON_ZERO;
            case "position_tex_color" -> isSky ? LumenAlphaTest.OFF : LumenAlphaTest.CUTOUT;
            case "rendertype_solid", "rendertype_translucent", "rendertype_translucent_moving_block",
                    "rendertype_tripwire" -> blockModelAlphaTest(phase, isShadowPass);
            case "rendertype_entity_solid" -> isShadowPass || isBlockEntities || isHand(phase)
                    ? LumenAlphaTest.CUTOUT : LumenAlphaTest.OFF;
            case "rendertype_entity_alpha" -> isShadowPass ? LumenAlphaTest.CUTOUT : LumenAlphaTest.VERTEX_ALPHA;
            case "rendertype_eyes" -> isShadowPass || isBlockEntities ? LumenAlphaTest.CUTOUT : LumenAlphaTest.NON_ZERO;
            default -> alphaTestByShaderPrefix(shader, phase, isShadowPass);
        };
    }

    private static LumenProgramKind skyKind(String shader) {
        return switch (shader) {
            case "position", "position_color" -> LumenProgramKind.GBUFFERS_SKYBASIC;
            case "position_tex", "position_tex_color" -> LumenProgramKind.GBUFFERS_SKYTEXTURED;
            default -> KEEP_VANILLA_SHADER;
        };
    }

    private static LumenProgramKind cloudsKind(String shader) {
        boolean isCloudShader = shader.equals("rendertype_clouds") || shader.startsWith("position_tex_color");
        return isCloudShader ? LumenProgramKind.GBUFFERS_CLOUDS : KEEP_VANILLA_SHADER;
    }

    private static LumenProgramKind weatherKind(String shader, LumenWorldPhase phase) {
        if (shader.equals("particle") || shader.equals("rendertype_weather")) {
            return LumenProgramKind.GBUFFERS_WEATHER;
        }
        return kindByShaderName(shader, phase);
    }

    private static LumenProgramKind handKind(String shader, LumenWorldPhase phase) {
        if (!isEntityLike(shader)) {
            return kindByShaderName(shader, phase);
        }
        return handKindByTranslucency(isTranslucent(shader) || phase == LumenWorldPhase.HAND_TRANSLUCENT);
    }

    private static LumenProgramKind handKindByTranslucency(boolean isTranslucent) {
        return isTranslucent ? LumenProgramKind.GBUFFERS_HAND_WATER : LumenProgramKind.GBUFFERS_HAND;
    }

    private static LumenProgramKind blockEntityKind(String shader, LumenWorldPhase phase) {
        boolean isBlockEntityGeometry = isEntityLike(shader) || shader.startsWith("rendertype_solid")
                || shader.startsWith("rendertype_cutout");
        if (!isBlockEntityGeometry) {
            return kindByShaderName(shader, phase);
        }
        return isTranslucent(shader) ? LumenProgramKind.GBUFFERS_BLOCK_TRANSLUCENT : LumenProgramKind.GBUFFERS_BLOCK;
    }

    private static LumenProgramKind kindByShaderName(String shader, LumenWorldPhase phase) {
        return switch (shader) {
            case "rendertype_solid" -> LumenProgramKind.GBUFFERS_TERRAIN_SOLID;
            case "rendertype_cutout_mipped" -> LumenProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP;
            case "rendertype_cutout" -> LumenProgramKind.GBUFFERS_TERRAIN_CUTOUT;
            case "rendertype_translucent", "rendertype_tripwire", "rendertype_translucent_moving_block" ->
                    LumenProgramKind.GBUFFERS_WATER;
            case "rendertype_entity_translucent", "rendertype_entity_translucent_cull",
                    "rendertype_entity_translucent_emissive", "rendertype_item_entity_translucent_cull" ->
                    LumenProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case "rendertype_beacon_beam" -> LumenProgramKind.GBUFFERS_BEACONBEAM;
            case "rendertype_eyes" -> LumenProgramKind.GBUFFERS_SPIDEREYES;
            case "rendertype_lines" -> LumenProgramKind.GBUFFERS_LINE;
            case "rendertype_lightning" -> LumenProgramKind.GBUFFERS_LIGHTNING;
            case "rendertype_leash", "position_color_lightmap", "position", "position_color" ->
                    LumenProgramKind.GBUFFERS_BASIC;
            case "rendertype_water_mask" -> KEEP_VANILLA_SHADER;
            case "rendertype_crumbling" -> LumenProgramKind.GBUFFERS_DAMAGEDBLOCK;
            case "rendertype_outline" -> LumenProgramKind.GBUFFERS_ENTITIES_GLOWING;
            case "rendertype_clouds" -> LumenProgramKind.GBUFFERS_CLOUDS;
            case "particle" -> particleKind(phase);
            case "position_tex", "position_tex_color", "position_color_tex_lightmap" ->
                    LumenProgramKind.GBUFFERS_TEXTURED;
            default -> kindByShaderPrefix(shader);
        };
    }

    private static LumenProgramKind particleKind(LumenWorldPhase phase) {
        boolean isWeather = phase == LumenWorldPhase.WEATHER;
        return isWeather ? LumenProgramKind.GBUFFERS_WEATHER : LumenProgramKind.GBUFFERS_PARTICLES;
    }

    private static LumenProgramKind kindByShaderPrefix(String shader) {
        if (isGlint(shader)) {
            return LumenProgramKind.GBUFFERS_ARMOR_GLINT;
        }
        if (isEntityLike(shader)) {
            return LumenProgramKind.GBUFFERS_ENTITIES;
        }
        return KEEP_VANILLA_SHADER;
    }

    private static LumenAlphaTest blockModelAlphaTest(LumenWorldPhase phase, boolean isShadowPass) {
        boolean cutsOutLikeMovingBlock = isShadowPass || phase == LumenWorldPhase.BLOCK_ENTITIES
                || phase == LumenWorldPhase.ENTITIES;
        return cutsOutLikeMovingBlock ? LumenAlphaTest.CUTOUT : LumenAlphaTest.OFF;
    }

    private static LumenAlphaTest alphaTestByShaderPrefix(String shader, LumenWorldPhase phase, boolean isShadowPass) {
        if (isGlint(shader)) {
            return LumenAlphaTest.NON_ZERO;
        }
        if (isText(shader)) {
            return isShadowPass || isHand(phase) ? LumenAlphaTest.NON_ZERO : LumenAlphaTest.CUTOUT;
        }
        return LumenAlphaTest.CUTOUT;
    }

    private static boolean isHand(LumenWorldPhase phase) {
        return phase == LumenWorldPhase.HAND || phase == LumenWorldPhase.HAND_TRANSLUCENT;
    }

    private static boolean isGlint(String shader) {
        return shader.startsWith("rendertype_glint") || shader.startsWith("rendertype_entity_glint")
                || shader.startsWith("rendertype_armor_glint") || shader.startsWith("rendertype_armor_entity_glint");
    }

    private static boolean isText(String shader) {
        return shader.startsWith("rendertype_text");
    }

    private static boolean isEntityLike(String shader) {
        return shader.startsWith("rendertype_entity") || shader.startsWith("rendertype_item_entity")
                || shader.startsWith("rendertype_armor") || shader.equals("rendertype_energy_swirl")
                || isText(shader) || shader.equals("rendertype_breeze_wind");
    }

    private static boolean isTranslucent(String shader) {
        return shader.contains(TRANSLUCENT_MARKER);
    }
}

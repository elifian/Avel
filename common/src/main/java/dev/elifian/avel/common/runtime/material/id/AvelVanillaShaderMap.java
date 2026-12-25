package dev.elifian.avel.common.runtime.material.id;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;

public final class AvelVanillaShaderMap {
    private static final AvelProgramKind KEEP_VANILLA_SHADER = null;
    private static final AvelProgramFamily SCREEN_SPACE_OR_UNKNOWN_GEOMETRY = null;
    private static final String TRANSLUCENT_MARKER = "translucent";

    private AvelVanillaShaderMap() {
    }

    public static AvelProgramKind kind(String shader, AvelWorldPhase phase) {
        if (shader == null || phase == null) return KEEP_VANILLA_SHADER;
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

    public static AvelProgramKind kind(AvelProgramFamily family, AvelWorldPhase phase) {
        return switch (family) {
            case BASIC -> AvelProgramKind.GBUFFERS_BASIC;
            case LINES -> AvelProgramKind.GBUFFERS_LINE;
            case TEXTURED -> AvelProgramKind.GBUFFERS_TEXTURED;
            case TEXTURED_LIT -> AvelProgramKind.GBUFFERS_TEXTURED_LIT;
            case TERRAIN -> AvelProgramKind.GBUFFERS_TERRAIN;
            case DAMAGED_BLOCK -> AvelProgramKind.GBUFFERS_DAMAGEDBLOCK;
            case BLOCK -> AvelProgramKind.GBUFFERS_BLOCK;
            case BLOCK_TRANSLUCENT -> AvelProgramKind.GBUFFERS_BLOCK_TRANSLUCENT;
            case BEACON_BEAM -> AvelProgramKind.GBUFFERS_BEACONBEAM;
            case ENTITIES -> AvelProgramKind.GBUFFERS_ENTITIES;
            case ENTITIES_TRANSLUCENT -> AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case ENTITIES_GLOWING -> AvelProgramKind.GBUFFERS_ENTITIES_GLOWING;
            case EYES -> AvelProgramKind.GBUFFERS_SPIDEREYES;
            case GLINT -> AvelProgramKind.GBUFFERS_ARMOR_GLINT;
            case ITEM -> AvelProgramKind.GBUFFERS_ITEM;
            case HAND -> handKindByTranslucency(phase == AvelWorldPhase.HAND_TRANSLUCENT);
            case PARTICLES -> AvelProgramKind.GBUFFERS_PARTICLES;
            case WATER -> AvelProgramKind.GBUFFERS_WATER;
            case WEATHER -> AvelProgramKind.GBUFFERS_WEATHER;
            case SKY_TEXTURED -> AvelProgramKind.GBUFFERS_SKYTEXTURED;
            case SKY_BASIC -> AvelProgramKind.GBUFFERS_SKYBASIC;
            case CLOUDS -> AvelProgramKind.GBUFFERS_CLOUDS;
        };
    }

    public static AvelProgramFamily family(AvelProgramKind kind) {
        if (kind == null) return SCREEN_SPACE_OR_UNKNOWN_GEOMETRY;
        return switch (kind) {
            case GBUFFERS_BASIC, GBUFFERS_LIGHTNING -> AvelProgramFamily.BASIC;
            case GBUFFERS_LINE -> AvelProgramFamily.LINES;
            case GBUFFERS_TEXTURED -> AvelProgramFamily.TEXTURED;
            case GBUFFERS_TEXTURED_LIT -> AvelProgramFamily.TEXTURED_LIT;
            case GBUFFERS_SKYBASIC -> AvelProgramFamily.SKY_BASIC;
            case GBUFFERS_SKYTEXTURED -> AvelProgramFamily.SKY_TEXTURED;
            case GBUFFERS_CLOUDS -> AvelProgramFamily.CLOUDS;
            case GBUFFERS_TERRAIN, GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT_MIP, GBUFFERS_TERRAIN_CUTOUT, SHADOW_SOLID, SHADOW_CUTOUT -> AvelProgramFamily.TERRAIN;
            case GBUFFERS_DAMAGEDBLOCK -> AvelProgramFamily.DAMAGED_BLOCK;
            case GBUFFERS_BLOCK, SHADOW_BLOCK -> AvelProgramFamily.BLOCK;
            case GBUFFERS_BLOCK_TRANSLUCENT -> AvelProgramFamily.BLOCK_TRANSLUCENT;
            case GBUFFERS_BEACONBEAM -> AvelProgramFamily.BEACON_BEAM;
            case GBUFFERS_ITEM -> AvelProgramFamily.ITEM;
            case GBUFFERS_ENTITIES, SHADOW_ENTITIES -> AvelProgramFamily.ENTITIES;
            case GBUFFERS_ENTITIES_TRANSLUCENT -> AvelProgramFamily.ENTITIES_TRANSLUCENT;
            case GBUFFERS_ENTITIES_GLOWING -> AvelProgramFamily.ENTITIES_GLOWING;
            case GBUFFERS_PARTICLES, GBUFFERS_PARTICLES_TRANSLUCENT -> AvelProgramFamily.PARTICLES;
            case GBUFFERS_ARMOR_GLINT -> AvelProgramFamily.GLINT;
            case GBUFFERS_SPIDEREYES -> AvelProgramFamily.EYES;
            case GBUFFERS_HAND, GBUFFERS_HAND_WATER -> AvelProgramFamily.HAND;
            case GBUFFERS_WEATHER -> AvelProgramFamily.WEATHER;
            case GBUFFERS_WATER, SHADOW_WATER -> AvelProgramFamily.WATER;
            case SETUP, BEGIN, SHADOW, SHADOW_LIGHTNING, SHADOWCOMP, PREPARE, DEFERRED, COMPOSITE, FINAL -> SCREEN_SPACE_OR_UNKNOWN_GEOMETRY;
        };
    }

    public static AvelProgramKind shadowKind(AvelProgramKind kind) {
        if (kind == null) return null;
        return switch (kind) {
            case GBUFFERS_TERRAIN_SOLID -> AvelProgramKind.SHADOW_SOLID;
            case GBUFFERS_TERRAIN_CUTOUT, GBUFFERS_TERRAIN_CUTOUT_MIP -> AvelProgramKind.SHADOW_CUTOUT;
            case GBUFFERS_WATER -> AvelProgramKind.SHADOW_WATER;
            case GBUFFERS_ENTITIES, GBUFFERS_ENTITIES_TRANSLUCENT, GBUFFERS_ENTITIES_GLOWING, GBUFFERS_SPIDEREYES, GBUFFERS_ARMOR_GLINT, GBUFFERS_ITEM, GBUFFERS_BEACONBEAM -> AvelProgramKind.SHADOW_ENTITIES;
            case GBUFFERS_BLOCK, GBUFFERS_BLOCK_TRANSLUCENT -> AvelProgramKind.SHADOW_BLOCK;
            case GBUFFERS_LIGHTNING -> AvelProgramKind.SHADOW_LIGHTNING;
            default -> AvelProgramKind.SHADOW;
        };
    }

    public static AvelProgramKind modModelKind(AvelWorldPhase phase) {
        return switch (phase) {
            case ENTITIES -> AvelProgramKind.GBUFFERS_ENTITIES;
            case ENTITIES_TRANSLUCENT -> AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case BLOCK_ENTITIES -> AvelProgramKind.GBUFFERS_BLOCK;
            case HAND, HAND_TRANSLUCENT -> handKindByTranslucency(phase == AvelWorldPhase.HAND_TRANSLUCENT);
            default -> KEEP_VANILLA_SHADER;
        };
    }

    public static AvelAlphaTest alphaTest(String shader, AvelWorldPhase phase, boolean isShadowPass) {
        if (shader == null) return AvelAlphaTest.CUTOUT;
        boolean isSky = phase == AvelWorldPhase.SKY && !isShadowPass;
        boolean isBlockEntities = phase == AvelWorldPhase.BLOCK_ENTITIES;
        return switch (shader) {
            case "position", "rendertype_lines", "rendertype_leash", "rendertype_lightning", "rendertype_beacon_beam" -> AvelAlphaTest.OFF;
            case "position_color" -> AvelAlphaTest.NON_ZERO;
            case "position_tex" -> isSky ? AvelAlphaTest.OFF : AvelAlphaTest.NON_ZERO;
            case "position_tex_color" -> isSky ? AvelAlphaTest.OFF : AvelAlphaTest.CUTOUT;
            case "rendertype_solid", "rendertype_translucent", "rendertype_translucent_moving_block", "rendertype_tripwire" -> blockModelAlphaTest(phase, isShadowPass);
            case "rendertype_entity_solid" -> isShadowPass || isBlockEntities || isHand(phase) ? AvelAlphaTest.CUTOUT : AvelAlphaTest.OFF;
            case "rendertype_entity_alpha" -> isShadowPass ? AvelAlphaTest.CUTOUT : AvelAlphaTest.VERTEX_ALPHA;
            case "rendertype_eyes" -> isShadowPass || isBlockEntities ? AvelAlphaTest.CUTOUT : AvelAlphaTest.NON_ZERO;
            default -> alphaTestByShaderPrefix(shader, phase, isShadowPass);
        };
    }

    /** Opaque vanilla entity shaders that discard on texture alpha alone, so a vertex colour with zero alpha (an RGB item tint) still draws. */
    public static boolean ignoresVertexAlpha(String shader) {
        return switch (shader) {
            case "rendertype_entity_solid", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull", "rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_smooth_cutout", "rendertype_entity_decal" -> true;
            default -> false;
        };
    }

    private static AvelProgramKind skyKind(String shader) {
        return switch (shader) {
            case "position", "position_color" -> AvelProgramKind.GBUFFERS_SKYBASIC;
            case "position_tex", "position_tex_color" -> AvelProgramKind.GBUFFERS_SKYTEXTURED;
            default -> KEEP_VANILLA_SHADER;
        };
    }

    private static AvelProgramKind cloudsKind(String shader) {
        boolean isCloudShader = shader.equals("rendertype_clouds") || shader.startsWith("position_tex_color");
        return isCloudShader ? AvelProgramKind.GBUFFERS_CLOUDS : KEEP_VANILLA_SHADER;
    }

    private static AvelProgramKind weatherKind(String shader, AvelWorldPhase phase) {
        if (shader.equals("particle") || shader.equals("rendertype_weather")) return AvelProgramKind.GBUFFERS_WEATHER;
        return kindByShaderName(shader, phase);
    }

    private static AvelProgramKind handKind(String shader, AvelWorldPhase phase) {
        if (!isEntityLike(shader)) return kindByShaderName(shader, phase);
        return handKindByTranslucency(isTranslucent(shader) || phase == AvelWorldPhase.HAND_TRANSLUCENT);
    }

    private static AvelProgramKind handKindByTranslucency(boolean isTranslucent) {
        return isTranslucent ? AvelProgramKind.GBUFFERS_HAND_WATER : AvelProgramKind.GBUFFERS_HAND;
    }

    private static AvelProgramKind blockEntityKind(String shader, AvelWorldPhase phase) {
        boolean isBlockEntityGeometry = isEntityLike(shader) || shader.startsWith("rendertype_solid") || shader.startsWith("rendertype_cutout");
        if (!isBlockEntityGeometry) return kindByShaderName(shader, phase);
        return isTranslucent(shader) ? AvelProgramKind.GBUFFERS_BLOCK_TRANSLUCENT : AvelProgramKind.GBUFFERS_BLOCK;
    }

    private static AvelProgramKind kindByShaderName(String shader, AvelWorldPhase phase) {
        return switch (shader) {
            case "rendertype_solid" -> AvelProgramKind.GBUFFERS_TERRAIN_SOLID;
            case "rendertype_cutout_mipped" -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP;
            case "rendertype_cutout" -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT;
            case "rendertype_translucent", "rendertype_tripwire", "rendertype_translucent_moving_block" -> AvelProgramKind.GBUFFERS_WATER;
            case "rendertype_entity_translucent", "rendertype_entity_translucent_cull", "rendertype_entity_translucent_emissive", "rendertype_item_entity_translucent_cull" -> AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case "rendertype_beacon_beam" -> AvelProgramKind.GBUFFERS_BEACONBEAM;
            case "rendertype_eyes" -> AvelProgramKind.GBUFFERS_SPIDEREYES;
            case "rendertype_lines" -> AvelProgramKind.GBUFFERS_LINE;
            case "rendertype_lightning" -> AvelProgramKind.GBUFFERS_LIGHTNING;
            case "rendertype_leash", "position_color_lightmap", "position", "position_color" -> AvelProgramKind.GBUFFERS_BASIC;
            case "rendertype_water_mask", "rendertype_outline" -> KEEP_VANILLA_SHADER;
            case "rendertype_crumbling" -> AvelProgramKind.GBUFFERS_DAMAGEDBLOCK;
            case "rendertype_clouds" -> AvelProgramKind.GBUFFERS_CLOUDS;
            case "particle" -> particleKind(phase);
            case "position_tex", "position_tex_color", "position_color_tex_lightmap" -> AvelProgramKind.GBUFFERS_TEXTURED;
            default -> kindByShaderPrefix(shader);
        };
    }

    private static AvelProgramKind particleKind(AvelWorldPhase phase) {
        boolean isWeather = phase == AvelWorldPhase.WEATHER;
        return isWeather ? AvelProgramKind.GBUFFERS_WEATHER : AvelProgramKind.GBUFFERS_PARTICLES;
    }

    private static AvelProgramKind kindByShaderPrefix(String shader) {
        if (isGlint(shader)) return AvelProgramKind.GBUFFERS_ARMOR_GLINT;
        if (isEntityLike(shader)) return AvelProgramKind.GBUFFERS_ENTITIES;
        return KEEP_VANILLA_SHADER;
    }

    private static AvelAlphaTest blockModelAlphaTest(AvelWorldPhase phase, boolean isShadowPass) {
        boolean cutsOutLikeMovingBlock = isShadowPass || phase == AvelWorldPhase.BLOCK_ENTITIES || phase == AvelWorldPhase.ENTITIES;
        return cutsOutLikeMovingBlock ? AvelAlphaTest.CUTOUT : AvelAlphaTest.OFF;
    }

    private static AvelAlphaTest alphaTestByShaderPrefix(String shader, AvelWorldPhase phase, boolean isShadowPass) {
        if (isGlint(shader)) return AvelAlphaTest.NON_ZERO;
        if (isText(shader)) return isShadowPass || isHand(phase) ? AvelAlphaTest.NON_ZERO : AvelAlphaTest.CUTOUT;
        return AvelAlphaTest.CUTOUT;
    }

    private static boolean isHand(AvelWorldPhase phase) {
        return phase == AvelWorldPhase.HAND || phase == AvelWorldPhase.HAND_TRANSLUCENT;
    }

    private static boolean isGlint(String shader) {
        return shader.startsWith("rendertype_glint") || shader.startsWith("rendertype_entity_glint") || shader.startsWith("rendertype_armor_glint") || shader.startsWith("rendertype_armor_entity_glint");
    }

    private static boolean isText(String shader) {
        return shader.startsWith("rendertype_text");
    }

    private static boolean isEntityLike(String shader) {
        return shader.startsWith("rendertype_entity") || shader.startsWith("rendertype_item_entity") || shader.startsWith("rendertype_armor") || shader.equals("rendertype_energy_swirl") || isText(shader) || shader.equals("rendertype_breeze_wind");
    }

    private static boolean isTranslucent(String shader) {
        return shader.contains(TRANSLUCENT_MARKER);
    }
}

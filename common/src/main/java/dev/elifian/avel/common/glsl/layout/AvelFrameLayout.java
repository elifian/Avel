package dev.elifian.avel.common.glsl.layout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AvelFrameLayout {
    public static final String BLOCK_NAME = "AvelFrame";
    /** Block of the uniforms packs and mods register; its members differ per pack. */
    public static final String CUSTOM_BLOCK_NAME = "AvelCustom";
    public static final int BINDING = 0;
    public static final int SKY_OBJECT_NONE = 0;
    public static final int SKY_OBJECT_SUN = 1;
    public static final int SKY_OBJECT_MOON = 2;
    public static final int SKY_OBJECT_STARS = 3;
    public static final int SKY_OBJECT_CLOUDS = 4;
    public static final int SKY_OBJECT_WEATHER = 5;
    private static final int STD140_VEC4_ALIGNMENT = 16;
    public static final int DRAW_DATA_SLOTS = 4;
    public static final int MAX_DYNAMIC_LIGHTS = 64;
    public static final int EMISSION_PALETTE_SIZE = 16;
    public static final int VEC4_ARRAY_STRIDE = 16;
    public static final int VANILLA_COLUMNS_RING_SIZE = 128;
    private static final int NOT_AN_ARRAY = 0;
    private static final MemberLayout LAYOUT = declareMembers();
    private static final List<Member> ORDERED_MEMBERS = LAYOUT.members;
    private static final Map<String, Member> MEMBERS_BY_NAME = indexByName(ORDERED_MEMBERS);
    public static final int SIZE = roundUp(LAYOUT.nextOffset, STD140_VEC4_ALIGNMENT);
    private static final String GLSL = blockDeclaration(ORDERED_MEMBERS, "std140");

    public enum Type {
        MAT4(64, 16, "mat4"),
        VEC4(16, 16, "vec4"),
        VEC3(12, 16, "vec3"),
        VEC2(8, 8, "vec2"),
        IVEC4(16, 16, "ivec4"),
        IVEC3(12, 16, "ivec3"),
        IVEC2(8, 8, "ivec2"),
        FLOAT(4, 4, "float"),
        INT(4, 4, "int");

        final int sizeBytes;
        final int alignmentBytes;
        final String glsl;

        Type(int sizeBytes, int alignmentBytes, String glsl) {
            this.sizeBytes = sizeBytes;
            this.alignmentBytes = alignmentBytes;
            this.glsl = glsl;
        }

        public String glsl() {
            return this.glsl;
        }
    }

    public record Member(String name, Type type, int offset, int arrayLength) {
        public boolean isArray() {
            return this.arrayLength > 0;
        }

        /** GLSL declaration of the member, without the semicolon. */
        public String declaration() {
            String declaration = this.type.glsl + " " + this.name;
            return this.isArray() ? declaration + "[" + this.arrayLength + "]" : declaration;
        }
    }

    private AvelFrameLayout() {
    }

    public static Member member(String name) {
        return MEMBERS_BY_NAME.get(name);
    }

    public static boolean contains(String name) {
        return MEMBERS_BY_NAME.containsKey(name);
    }

    public static String overridable(String name) {
        return switch (name) {
            case "velocity" -> "avelVelocity";
            case "eyeBrightnessM" -> "avelEyeBrightnessM";
            default -> null;
        };
    }

    public static String foreignGeometryOverridable(String name) {
        return switch (name) {
            case "gbufferProjection" -> "projectionMatrix";
            case "gbufferProjectionInverse" -> "projectionMatrixInverse";
            case "near" -> "avelProjectionNear";
            case "far" -> "avelProjectionFar";
            default -> null;
        };
    }

    public static String sceneDepthOverridable(String name) {
        return switch (name) {
            case "gbufferProjection" -> "avelSceneProjection";
            case "gbufferProjectionInverse" -> "avelSceneProjectionInverse";
            case "gbufferPreviousProjection" -> "avelScenePreviousProjection";
            case "far" -> "avelSceneFar";
            default -> null;
        };
    }

    public static String skyProgramOverridable(String name) {
        return switch (name) {
            case "sunAngle" -> "avelSkySunAngle";
            case "sunPosition" -> "avelSkySunPosition";
            default -> null;
        };
    }

    public static List<Member> members() {
        return Collections.unmodifiableList(ORDERED_MEMBERS);
    }

    public static int offset(String name) {
        Member member = MEMBERS_BY_NAME.get(name);
        if (member == null) throw new IllegalArgumentException("Unknown AvelFrame member " + name);
        return member.offset();
    }

    public static String glsl() {
        return GLSL;
    }

    private static MemberLayout declareMembers() {
        MemberLayout layout = new MemberLayout();
        declarePerDrawMembers(layout);
        declareMatrices(layout);
        declareFourComponentVectors(layout);
        declareThreeComponentVectors(layout);
        declareTwoComponentVectors(layout);
        declareViewAndTimeFloats(layout);
        declareEffectAndFogFloats(layout);
        declarePlayerFloats(layout);
        declareWorldAndAvelFloats(layout);
        declareTimeAndHeldItemInts(layout);
        declareRenderAndDimensionInts(layout);
        declarePlayerStateInts(layout);
        declareBiomeAndAvelInts(layout);
        return layout;
    }

    private static void declarePerDrawMembers(MemberLayout layout) {
        layout.mat4("modelViewMatrix");
        layout.mat4("modelViewMatrixInverse");
        layout.mat4("projectionMatrix");
        layout.mat4("projectionMatrixInverse");
        layout.floatValue("avelProjectionNear");
        layout.floatValue("avelProjectionFar");
        layout.mat4("normalMatrix");
        layout.mat4("textureMatrix");
        layout.vec4("avelColorModulator");
        layout.ivec4("blendFunc");
        layout.vec3("chunkOffset");
        layout.floatValue("alphaTestRef");
        layout.ivec2("gtextureSize");
        layout.ivec2("atlasSize");
        layout.intValue("renderStage");
        layout.intValue("avelSkyObject");
        layout.intValue("avelAlphaFunc");
        layout.intValue("avelShadowPass");
        layout.intValue("entityId");
        layout.intValue("blockEntityId");
        layout.intValue("currentRenderedItemId");
        layout.intValue("is_invisible");
        layout.mat4("avelChunkModel");
        layout.mat4("avelChunkMotion");
        layout.intValue("avelChunkTransformed");
        layout.vec3("avelEntityMotion");
        layout.mat4("avelHandMotion");
        layout.vec4("avelDrawEmission");
        layout.vec4("avelObjectGlow");
        layout.vec4("avelObjectOutline");
        layout.vec4("avelObjectDissolve");
        layout.vec4("avelObjectDissolveEdge");
        layout.intValue("avelDrawFlags");
        layout.vec4Array("avelDrawData", DRAW_DATA_SLOTS);
    }

    private static void declareMatrices(MemberLayout layout) {
        layout.mat4("gbufferModelView");
        layout.mat4("gbufferModelViewInverse");
        layout.mat4("gbufferPreviousModelView");
        layout.mat4("gbufferProjection");
        layout.mat4("gbufferProjectionInverse");
        layout.mat4("gbufferPreviousProjection");
        layout.mat4("avelSceneProjection");
        layout.mat4("avelSceneProjectionInverse");
        layout.mat4("avelScenePreviousProjection");
        layout.mat4("shadowProjection");
        layout.mat4("shadowProjectionInverse");
        layout.mat4("shadowModelView");
        layout.mat4("shadowModelViewInverse");
    }

    private static void declareFourComponentVectors(MemberLayout layout) {
        layout.vec4("entityColor");
        layout.vec4("lightningBoltPosition");
        layout.vec4("avelSkyTint");
        layout.vec4("avelSceneDepthPlanes");
    }

    private static void declareThreeComponentVectors(MemberLayout layout) {
        layout.vec3("cameraPosition");
        layout.vec3("previousCameraPosition");
        layout.vec3("sunPosition");
        layout.vec3("moonPosition");
        layout.vec3("shadowLightPosition");
        layout.vec3("upPosition");
        layout.vec3("skyColor");
        layout.vec3("fogColor");
        layout.vec3("eyePosition");
        layout.vec3("relativeEyePosition");
        layout.vec3("playerLookVector");
        layout.vec3("playerBodyVector");
        layout.vec3("cameraPositionFract");
        layout.vec3("previousCameraPositionFract");
        layout.vec3("avelSunColor");
        layout.vec3("avelMoonColor");
        layout.vec3("avelSkySunPosition");
        layout.vec3("heldBlockLightColor");
        layout.vec3("heldBlockLightColor2");
        layout.vec3("currentSelectedBlockPos");
        layout.ivec3("cameraPositionInt");
        layout.ivec3("previousCameraPositionInt");
        layout.ivec3("currentDate");
        layout.ivec3("currentTime");
    }

    private static void declareTwoComponentVectors(MemberLayout layout) {
        layout.ivec2("eyeBrightness");
        layout.ivec2("eyeBrightnessSmooth");
        layout.ivec2("currentYearTime");
        layout.vec2("texelSize");
    }

    private static void declareViewAndTimeFloats(MemberLayout layout) {
        layout.floatValue("viewWidth");
        layout.floatValue("viewHeight");
        layout.floatValue("aspectRatio");
        layout.floatValue("near");
        layout.floatValue("far");
        layout.floatValue("avelSceneFar");
        layout.floatValue("avelVanillaFadeStart");
        layout.floatValue("avelVanillaFadeEnd");
        layout.floatValue("avelWorldReach");
        layout.floatValue("sunAngle");
        layout.floatValue("shadowAngle");
        layout.floatValue("rainStrength");
        layout.floatValue("wetness");
        layout.floatValue("frameTime");
        layout.floatValue("frameTimeCounter");
        layout.floatValue("avel_previousFrameTimeCounter");
    }

    private static void declareEffectAndFogFloats(MemberLayout layout) {
        layout.floatValue("nightVision");
        layout.floatValue("blindness");
        layout.floatValue("darknessFactor");
        layout.floatValue("darknessLightFactor");
        layout.floatValue("screenBrightness");
        layout.floatValue("centerDepthSmooth");
        layout.floatValue("eyeAltitude");
        layout.floatValue("fogStart");
        layout.floatValue("fogEnd");
        layout.floatValue("fogDensity");
        layout.floatValue("thunderStrength");
        layout.floatValue("endFlashIntensity");
    }

    private static void declarePlayerFloats(MemberLayout layout) {
        layout.floatValue("playerMood");
        layout.floatValue("constantMood");
        layout.floatValue("currentPlayerHealth");
        layout.floatValue("maxPlayerHealth");
        layout.floatValue("currentPlayerHunger");
        layout.floatValue("maxPlayerHunger");
        layout.floatValue("currentPlayerAir");
        layout.floatValue("maxPlayerAir");
        layout.floatValue("currentPlayerArmor");
        layout.floatValue("maxPlayerArmor");
    }

    private static void declareWorldAndAvelFloats(MemberLayout layout) {
        layout.floatValue("cloudTime");
        layout.floatValue("cloudHeight");
        layout.floatValue("ambientLight");
        layout.floatValue("avelRenderScale");
        layout.floatValue("avelBlockLightTint");
        layout.floatValue("avelExposure");
        layout.floatValue("avelSunGlow");
        layout.floatValue("avelSkySunAngle");
        layout.floatValue("temperature");
        layout.floatValue("rainfall");
        layout.floatValue("avelVelocity");
        layout.floatValue("avelEyeBrightnessM");
        layout.floatValue("avelPuddleWetness");
        layout.floatValue("avelPostWeight");
        layout.floatValue("avelColorBlindnessSeverity");
        layout.floatValue("avelColorBlindnessRedGreen");
        layout.floatValue("avelColorBlindnessBlueYellow");
        layout.floatValue("avelBrightnessLimit");
        layout.floatValue("avelScreenEffectScale");
        layout.floatValue("avelFovEffectScale");
    }

    private static void declareTimeAndHeldItemInts(MemberLayout layout) {
        layout.intValue("worldTime");
        layout.intValue("worldDay");
        layout.intValue("moonPhase");
        layout.intValue("frameCounter");
        layout.intValue("isEyeInWater");
        layout.intValue("heldItemId");
        layout.intValue("heldBlockLightValue");
        layout.intValue("heldItemId2");
        layout.intValue("heldBlockLightValue2");
        layout.intValue("fogMode");
        layout.intValue("fogShape");
        layout.intValue("hideGUI");
        layout.intValue("avelColorBlindness");
        layout.intValue("avelColorCorrection");
        layout.intValue("avelFlashProtection");
    }

    private static void declareRenderAndDimensionInts(MemberLayout layout) {
        layout.intValue("isSpectator");
        layout.intValue("isRightHanded");
        layout.intValue("bedrockLevel");
        layout.intValue("heightLimit");
        layout.intValue("logicalHeightLimit");
        layout.intValue("hasSkylight");
        layout.intValue("hasCeiling");
        layout.intValue("avelBakedShade");
        layout.intValue("firstPersonCamera");
    }

    private static void declarePlayerStateInts(MemberLayout layout) {
        layout.intValue("isSleeping");
        layout.intValue("isHurt");
        layout.intValue("isInvisible");
        layout.intValue("isBurning");
        layout.intValue("isOnGround");
        layout.intValue("colorSpace");
        layout.intValue("currentColorSpace");
        layout.intValue("is_burning");
        layout.intValue("is_hurt");
        layout.intValue("is_on_ground");
        layout.intValue("is_sneaking");
        layout.intValue("is_sprinting");
        layout.intValue("is_alive");
    }

    private static void declareBiomeAndAvelInts(MemberLayout layout) {
        layout.intValue("biome");
        layout.intValue("biome_category");
        layout.intValue("biome_precipitation");
        layout.intValue("currentSelectedBlockId");
        layout.intValue("dimension");
        layout.intValue("terrainIconSize");
        layout.intValue("avelFlags");
        layout.intValue("avelPackElements");
        layout.intValue("avelSkyOverride");
        layout.intValue("avelDynamicLightCount");
        layout.intValue("avelDynamicLightFirstOccluded");
        layout.vec4Array("avelDynamicLightPositions", MAX_DYNAMIC_LIGHTS);
        layout.vec4Array("avelDynamicLightColors", MAX_DYNAMIC_LIGHTS);
        layout.vec4Array("avelDynamicLightCones", MAX_DYNAMIC_LIGHTS);
        layout.vec4Array("avelDynamicLightExtents", MAX_DYNAMIC_LIGHTS);
        layout.vec4Array("avelEmissionPalette", EMISSION_PALETTE_SIZE);
    }

    private static Map<String, Member> indexByName(List<Member> members) {
        Map<String, Member> byName = new LinkedHashMap<>();
        for (Member member : members) byName.put(member.name(), member);
        return byName;
    }

    private static String blockDeclaration(List<Member> members, String layout) {
        StringBuilder text = new StringBuilder();
        text.append("layout(").append(layout).append(") uniform ").append(BLOCK_NAME).append(" {\n");
        for (Member member : members) text.append("    ").append(member.declaration()).append(";\n");
        text.append("};\n");
        return text.toString();
    }

    private static int roundUp(int value, int multiple) {
        return (value + multiple - 1) / multiple * multiple;
    }

    private static final class MemberLayout {
        final List<Member> members = new ArrayList<>();
        int nextOffset;

        void mat4(String name) {
            this.add(name, Type.MAT4);
        }

        void vec4(String name) {
            this.add(name, Type.VEC4);
        }

        void vec3(String name) {
            this.add(name, Type.VEC3);
        }

        void vec2(String name) {
            this.add(name, Type.VEC2);
        }

        void ivec4(String name) {
            this.add(name, Type.IVEC4);
        }

        void ivec3(String name) {
            this.add(name, Type.IVEC3);
        }

        void ivec2(String name) {
            this.add(name, Type.IVEC2);
        }

        void floatValue(String name) {
            this.add(name, Type.FLOAT);
        }

        void intValue(String name) {
            this.add(name, Type.INT);
        }

        void vec4Array(String name, int length) {
            this.nextOffset = roundUp(this.nextOffset, STD140_VEC4_ALIGNMENT);
            this.members.add(new Member(name, Type.VEC4, this.nextOffset, length));
            this.nextOffset += VEC4_ARRAY_STRIDE * length;
        }

        private void add(String name, Type type) {
            this.nextOffset = roundUp(this.nextOffset, type.alignmentBytes);
            this.members.add(new Member(name, type, this.nextOffset, NOT_AN_ARRAY));
            this.nextOffset += type.sizeBytes;
        }
    }
}

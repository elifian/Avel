package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.runtime.graph.AvelSlotTable;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.CallerBound;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ColorBuffer;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ColorImage;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.CustomTexture;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.DepthBuffer;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.Fixed;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ModTarget;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ProviderBuffer;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ProviderTexture;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.SampledImage;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.SceneDepth;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShaderTexture;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowColor;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowColorImage;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowDepth;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.ShadowHardwareDepth;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.TextureShape;
import dev.elifian.avel.common.runtime.program.AvelSamplerSource.WritableImage;
import dev.elifian.avel.common.runtime.texture.AvelCustomTextureSlots;
import dev.elifian.avel.common.runtime.texture.AvelImageDeclaration;
import dev.elifian.avel.common.runtime.texture.target.AvelModTargets;
import dev.elifian.avel.common.runtime.texture.target.AvelTargetSettings;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * What each sampler of a classic pack program reads, decided from its name and type and the pack's declarations,
 * without a GPU. The graph import turns it into resource reads.
 */
final class AvelIrisSamplers {
    static final String WATER_SHADOW_SAMPLER = "watershadow";
    private static final String SHADOW_COLOR_PREFIX = "shadowcolor";
    private static final String SHADOW_COLOR_IMAGE_PREFIX = "shadowcolorimg";
    private static final String COLOR_IMAGE_PREFIX = "colorimg";
    private static final String COLOR_TEXTURE_PREFIX = "colortex";
    private static final String CHAOSLIB_SAMPLER_PREFIX = "chaos_";
    private static final int SHADER_TEXTURE_COUNT = 12;
    private static final int NOT_A_TEXTURE_SAMPLER = 0;
    private static final int ONE_DIMENSIONAL = 1;
    private static final int TWO_DIMENSIONAL = 2;
    private static final int THREE_DIMENSIONAL = 3;

    private final AvelCustomTextureSlots customTextures;
    private final Map<String, AvelImageDeclaration> imagesByName = new HashMap<>();
    private final Map<String, AvelImageDeclaration> imagesBySampler = new HashMap<>();
    private final AvelCustomUniforms customUniforms;

    AvelIrisSamplers(AvelCustomTextureSlots customTextures, List<AvelImageDeclaration> images, AvelCustomUniforms customUniforms) {
        this.customTextures = customTextures;
        this.customUniforms = customUniforms;
        for (AvelImageDeclaration image : images) {
            this.imagesByName.put(image.name(), image);
            if (image.hasSampler()) this.imagesBySampler.put(image.samplerName(), image);
        }
    }

    /** Color buffers whose custom texture overrides this program no longer sees, because its pass chain wrote them. */
    static int hiddenOverrides(AvelProgramKind.Group group, int writtenColorBuffers) {
        return isGeometryGroup(group) ? 0 : writtenColorBuffers;
    }

    /**
     * @param declaresWaterShadow the program declares {@code watershadow}, which moves {@code shadow} to shadowtex1
     */
    static Scope scope(AvelProgramKind.Group group, int hiddenOverrides, boolean declaresWaterShadow) {
        return new Scope(customTextureStage(group), isGeometryGroup(group), group.isFullscreen(), hiddenOverrides, declaresWaterShadow);
    }

    AvelSamplerSource source(Scope scope, String name, String type) {
        AvelSamplerSource declared = this.declaredSource(scope, name, type);
        return declared != null ? declared : builtInSource(scope, name);
    }

    private AvelSamplerSource declaredSource(Scope scope, String name, String type) {
        if (AvelModTargets.isDeclared(name)) return new ModTarget(name);
        int dimensions = samplerDimensions(type);
        String typedKey = dimensions == NOT_A_TEXTURE_SAMPLER ? null : this.customTextures.typedKey(scope.textureStage(), name, dimensions);
        if (typedKey != null) return new CustomTexture(typedKey, textureShape(dimensions));
        AvelImageDeclaration image = this.imagesByName.get(name);
        if (image != null) return new WritableImage(image);
        AvelImageDeclaration sampledImage = this.imagesBySampler.get(name);
        if (sampledImage != null) return new SampledImage(sampledImage);
        String untypedKey = isOverrideHidden(name, scope.hiddenOverrides()) ? null : this.customTextures.untypedKey(scope.textureStage(), name);
        if (untypedKey != null) return new CustomTexture(untypedKey, TextureShape.TWO_DIMENSIONAL);
        if (this.customUniforms.declaresSampler(name)) {
            return this.customUniforms.isBufferSampler(name) ? new ProviderBuffer(name) : new ProviderTexture(name);
        }
        return null;
    }

    /** Returns the source of a sampler the transformer or an injection declares, or null for one of the pack's own. */
    static @Nullable Fixed generatedSource(String name) {
        return switch (name) {
            case "avel_surfaceTexture" -> Fixed.ALBEDO;
            case "avel_lightmap" -> Fixed.LIGHTMAP;
            case "avel_skyOverride" -> Fixed.SKY_OVERRIDE;
            case "avel_screen" -> Fixed.SCREEN;
            case "avel_geometryDepth" -> Fixed.GEOMETRY_DEPTH;
            case "avel_geometryOpaqueDepth" -> Fixed.GEOMETRY_OPAQUE_DEPTH;
            case "avel_mainDepth0" -> Fixed.MAIN_DEPTH;
            case "avel_vanillaColumns" -> Fixed.VANILLA_COLUMNS;
            case "avel_movedBlocks" -> Fixed.MOVED_BLOCKS;
            default -> null;
        };
    }

    private static AvelSamplerSource builtInSource(Scope scope, String name) {
        Fixed generated = generatedSource(name);
        if (generated != null) return generated;
        return switch (name) {
            case "gtexture", "texture", "tex" -> scope.isGeometryProgram() ? Fixed.ALBEDO : new ColorBuffer(0);
            case "lightmap" -> Fixed.LIGHTMAP;
            case "normals" -> Fixed.NORMALS;
            case "specular" -> Fixed.SPECULAR;
            case "noisetex" -> Fixed.NOISE;
            case "depthtex0", "gdepthtex" -> depthSource(0, scope.readsSceneDepth());
            case "depthtex1" -> depthSource(1, scope.readsSceneDepth());
            case "depthtex2" -> depthSource(2, scope.readsSceneDepth());
            case "shadowtex0", WATER_SHADOW_SAMPLER -> new ShadowDepth(0);
            case "shadowtex1" -> new ShadowDepth(1);
            case "shadowtex0HW" -> new ShadowHardwareDepth(0);
            case "shadowtex1HW" -> new ShadowHardwareDepth(1);
            case "shadow" -> new ShadowDepth(scope.declaresWaterShadow() ? 1 : 0);
            case SHADOW_COLOR_PREFIX -> new ShadowColor(0);
            default -> numberedOrLegacySource(name);
        };
    }

    private static AvelSamplerSource depthSource(int index, boolean readsSceneDepth) {
        return readsSceneDepth ? new SceneDepth(index) : new DepthBuffer(index);
    }

    private static AvelSamplerSource numberedOrLegacySource(String name) {
        if (name.startsWith(COLOR_IMAGE_PREFIX)) {
            int index = AvelTargetSettings.parseBufferIndex(name.substring(COLOR_IMAGE_PREFIX.length()));
            return isIndexBelow(index, AvelTargetSettings.COLOR_BUFFERS) ? new ColorImage(index) : Fixed.BLACK;
        }
        if (name.startsWith(SHADOW_COLOR_IMAGE_PREFIX)) {
            int index = AvelTargetSettings.parseBufferIndex(name.substring(SHADOW_COLOR_IMAGE_PREFIX.length()));
            return isIndexBelow(index, AvelTargetSettings.SHADOW_COLOR_BUFFERS) ? new ShadowColorImage(index) : Fixed.BLACK;
        }
        if (name.startsWith(SHADOW_COLOR_PREFIX)) {
            int index = AvelTargetSettings.parseBufferIndex(name.substring(SHADOW_COLOR_PREFIX.length()));
            return isIndexBelow(index, AvelTargetSettings.SHADOW_COLOR_BUFFERS) ? new ShadowColor(index) : Fixed.BLACK;
        }
        if (name.startsWith(COLOR_TEXTURE_PREFIX)) {
            int index = AvelTargetSettings.parseBufferIndex(name.substring(COLOR_TEXTURE_PREFIX.length()));
            return isIndexBelow(index, AvelTargetSettings.COLOR_BUFFERS) ? new ColorBuffer(index) : Fixed.BLACK;
        }
        if (name.startsWith(CHAOSLIB_SAMPLER_PREFIX)) return CallerBound.CHAOSLIB;
        if (name.startsWith(AvelSlotTable.SHADER_TEXTURE_PREFIX)) {
            int index = AvelTargetSettings.parseBufferIndex(name.substring(AvelSlotTable.SHADER_TEXTURE_PREFIX.length()));
            return isIndexBelow(index, SHADER_TEXTURE_COUNT) ? new ShaderTexture(index) : Fixed.BLACK;
        }
        int legacyIndex = AvelTargetSettings.legacyColorBufferIndex(name);
        return legacyIndex >= 0 ? new ColorBuffer(legacyIndex) : Fixed.BLACK;
    }

    private static boolean isIndexBelow(int index, int count) {
        return index >= 0 && index < count;
    }

    private static boolean isGeometryGroup(AvelProgramKind.Group group) {
        return group == AvelProgramKind.Group.GBUFFERS || group == AvelProgramKind.Group.SHADOW;
    }

    private static boolean isOverrideHidden(String name, int hiddenOverrides) {
        int index = name.startsWith(COLOR_TEXTURE_PREFIX) ? AvelTargetSettings.parseBufferIndex(name.substring(COLOR_TEXTURE_PREFIX.length())) : AvelTargetSettings.legacyColorBufferIndex(name);
        return isIndexBelow(index, AvelTargetSettings.COLOR_BUFFERS) && (hiddenOverrides & 1 << index) != 0;
    }

    private static int samplerDimensions(String type) {
        boolean isIntegerSampler = type.startsWith("isampler") || type.startsWith("usampler");
        return switch (isIntegerSampler ? type.substring(1) : type) {
            case "sampler1D" -> ONE_DIMENSIONAL;
            case "sampler2D" -> TWO_DIMENSIONAL;
            case "sampler3D" -> THREE_DIMENSIONAL;
            default -> NOT_A_TEXTURE_SAMPLER;
        };
    }

    private static TextureShape textureShape(int dimensions) {
        return switch (dimensions) {
            case ONE_DIMENSIONAL -> TextureShape.ONE_DIMENSIONAL;
            case THREE_DIMENSIONAL -> TextureShape.THREE_DIMENSIONAL;
            default -> TextureShape.TWO_DIMENSIONAL;
        };
    }

    private static String customTextureStage(AvelProgramKind.Group group) {
        return switch (group) {
            case SHADOW -> "shadow";
            case GBUFFERS -> "gbuffers";
            case SHADOWCOMP -> "shadowcomp";
            case PREPARE -> "prepare";
            case SETUP -> "setup";
            case BEGIN -> "begin";
            case DEFERRED -> "deferred";
            default -> "composite";
        };
    }

    /** What one program's samplers resolve against. */
    record Scope(String textureStage, boolean isGeometryProgram, boolean readsSceneDepth, int hiddenOverrides, boolean declaresWaterShadow) {
    }
}

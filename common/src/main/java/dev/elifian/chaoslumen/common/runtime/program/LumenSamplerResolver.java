package dev.elifian.chaoslumen.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.CallerBound;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ColorBuffer;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.CustomTexture;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.DepthBuffer;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.Fixed;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ModTarget;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ProviderBuffer;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ProviderTexture;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.SampledImage;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.SceneDepth;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShaderTexture;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShadowColor;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShadowDepth;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.ShadowHardwareDepth;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.TextureShape;
import dev.elifian.chaoslumen.common.runtime.program.LumenSamplerSource.WritableImage;
import dev.elifian.chaoslumen.common.runtime.texture.LumenImage;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenModTargets;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenCustomUniforms;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class LumenSamplerResolver {
    private static final int SHADOW_COLOR_SAMPLER_COUNT = 8;
    private static final String SHADOW_COLOR_PREFIX = "shadowcolor";
    private static final String COLOR_TEXTURE_PREFIX = "colortex";
    private static final String SHADER_TEXTURE_PREFIX = "lumen_shaderTexture";
    private static final String CHAOSLIB_SAMPLER_PREFIX = "chaos_";
    private static final int SHADER_TEXTURE_COUNT = 12;
    private static final String WATER_SHADOW_SAMPLER = "watershadow";
    private static final int NOT_A_TEXTURE_SAMPLER = 0;
    private static final int ONE_DIMENSIONAL = 1;
    private static final int TWO_DIMENSIONAL = 2;
    private static final int THREE_DIMENSIONAL = 3;

    private final LumenTargets targets;
    private final LumenCustomUniforms customUniforms;
    private final Map<LumenProgram.Variant, ResolvedSources> sourcesByVariant = new IdentityHashMap<>();

    LumenSamplerResolver(LumenTargets targets, LumenCustomUniforms customUniforms) {
        this.targets = targets;
        this.customUniforms = customUniforms;
    }

    List<LumenSamplerSource> sources(LumenProgram program, LumenProgram.Variant variant, int writtenColorBuffers,
            boolean isBindingForeignGeometry) {
        LumenProgramKind.Group group = program.kind().group();
        int hiddenOverrides = isGeometryGroup(group) ? 0 : writtenColorBuffers;
        ResolvedSources resolved = this.sourcesByVariant.get(variant);
        if (resolved == null || resolved.hiddenOverrides() != hiddenOverrides) {
            boolean readsGeometryDepth = isBindingForeignGeometry && program.source().id().addonName() == null;
            resolved = new ResolvedSources(hiddenOverrides,
                    resolveSources(group, variant.samplerUniforms(), hiddenOverrides, readsGeometryDepth));
            this.sourcesByVariant.put(variant, resolved);
        }
        return resolved.sources();
    }

    void clear() {
        this.sourcesByVariant.clear();
    }

    private List<LumenSamplerSource> resolveSources(LumenProgramKind.Group group,
            List<LumenProgram.SamplerUniform> samplers, int hiddenOverrides, boolean readsGeometryDepth) {
        boolean isGeometryProgram = isGeometryGroup(group);
        boolean readsSceneDepth = group.isFullscreen();
        String textureStage = customTextureStage(group);
        boolean declaresWaterShadow = declaresSampler(samplers, WATER_SHADOW_SAMPLER);
        List<LumenSamplerSource> sources = new ArrayList<>(samplers.size());
        for (LumenProgram.SamplerUniform sampler : samplers) {
            LumenSamplerSource declared = declaredSource(sampler, textureStage, hiddenOverrides);
            sources.add(declared != null ? declared
                    : builtInSource(sampler.name(), isGeometryProgram, readsSceneDepth, readsGeometryDepth,
                            declaresWaterShadow));
        }
        return List.copyOf(sources);
    }

    private LumenSamplerSource declaredSource(LumenProgram.SamplerUniform sampler, String textureStage,
            int hiddenOverrides) {
        String name = sampler.name();
        if (LumenModTargets.isDeclared(name)) {
            return new ModTarget(name);
        }
        int dimensions = samplerDimensions(sampler.type());
        ChaosGpuTexture typedTexture = dimensions == NOT_A_TEXTURE_SAMPLER ? null
                : this.targets.typedCustomTexture(textureStage, name, dimensions);
        if (typedTexture != null) {
            return new CustomTexture(typedTexture, textureShape(dimensions));
        }
        LumenImage image = this.targets.image(name);
        if (image != null) {
            return new WritableImage(image);
        }
        LumenImage sampledImage = this.targets.imageForSampler(name);
        if (sampledImage != null) {
            return new SampledImage(sampledImage);
        }
        ChaosGpuTexture customTexture = isOverrideHidden(name, hiddenOverrides) ? null
                : this.targets.customTexture(textureStage, name);
        if (customTexture != null) {
            return new CustomTexture(customTexture, TextureShape.TWO_DIMENSIONAL);
        }
        if (this.customUniforms.declaresSampler(name)) {
            return this.customUniforms.isBufferSampler(name) ? new ProviderBuffer(name) : new ProviderTexture(name);
        }
        return null;
    }

    private static LumenSamplerSource builtInSource(String name, boolean isGeometryProgram, boolean readsSceneDepth,
            boolean readsGeometryDepth, boolean declaresWaterShadow) {
        return switch (name) {
            case "gtexture", "texture", "tex" -> isGeometryProgram ? Fixed.ALBEDO : new ColorBuffer(0);
            case "lumen_surfaceTexture" -> Fixed.ALBEDO;
            case "lightmap", "lumen_lightmap" -> Fixed.LIGHTMAP;
            case "normals" -> Fixed.NORMALS;
            case "specular" -> Fixed.SPECULAR;
            case "noisetex" -> Fixed.NOISE;
            case "lumen_skyOverride" -> Fixed.SKY_OVERRIDE;
            case "lumen_screen" -> Fixed.SCREEN;
            case "lumen_geometryDepth" -> Fixed.GEOMETRY_DEPTH;
            case "lumen_geometryOpaqueDepth" -> Fixed.GEOMETRY_OPAQUE_DEPTH;
            case "lumen_mainDepth0" -> new DepthBuffer(0);
            case "lumen_mainDepth1" -> new DepthBuffer(1);
            case "lumen_mainDepth2" -> new DepthBuffer(2);
            case "depthtex0", "gdepthtex" -> depthSource(0, readsSceneDepth);
            case "depthtex1" -> readsGeometryDepth ? Fixed.GEOMETRY_OPAQUE_DEPTH : depthSource(1, readsSceneDepth);
            case "depthtex2" -> readsGeometryDepth ? Fixed.GEOMETRY_OPAQUE_DEPTH : depthSource(2, readsSceneDepth);
            case "shadowtex0", WATER_SHADOW_SAMPLER -> new ShadowDepth(0);
            case "shadowtex1" -> new ShadowDepth(1);
            case "shadowtex0HW" -> new ShadowHardwareDepth(0);
            case "shadowtex1HW" -> new ShadowHardwareDepth(1);
            case "shadow" -> new ShadowDepth(declaresWaterShadow ? 1 : 0);
            case SHADOW_COLOR_PREFIX -> new ShadowColor(0);
            default -> numberedOrLegacySource(name);
        };
    }

    private static LumenSamplerSource depthSource(int index, boolean readsSceneDepth) {
        return readsSceneDepth ? new SceneDepth(index) : new DepthBuffer(index);
    }

    private static LumenSamplerSource numberedOrLegacySource(String name) {
        if (name.startsWith(SHADOW_COLOR_PREFIX)) {
            int index = LumenTargets.parseBufferIndex(name.substring(SHADOW_COLOR_PREFIX.length()));
            return isIndexBelow(index, SHADOW_COLOR_SAMPLER_COUNT) ? new ShadowColor(index) : Fixed.BLACK;
        }
        if (name.startsWith(COLOR_TEXTURE_PREFIX)) {
            int index = LumenTargets.parseBufferIndex(name.substring(COLOR_TEXTURE_PREFIX.length()));
            return isIndexBelow(index, LumenTargets.MAX_COLOR_BUFFERS) ? new ColorBuffer(index) : Fixed.BLACK;
        }
        if (name.startsWith(CHAOSLIB_SAMPLER_PREFIX)) {
            return CallerBound.CHAOSLIB;
        }
        if (name.startsWith(SHADER_TEXTURE_PREFIX)) {
            int index = LumenTargets.parseBufferIndex(name.substring(SHADER_TEXTURE_PREFIX.length()));
            return isIndexBelow(index, SHADER_TEXTURE_COUNT) ? new ShaderTexture(index) : Fixed.BLACK;
        }
        int legacyIndex = LumenTargets.legacyColorBufferIndex(name);
        return legacyIndex >= 0 ? new ColorBuffer(legacyIndex) : Fixed.BLACK;
    }

    private static boolean isIndexBelow(int index, int count) {
        return index >= 0 && index < count;
    }

    private static boolean isGeometryGroup(LumenProgramKind.Group group) {
        return group == LumenProgramKind.Group.GBUFFERS || group == LumenProgramKind.Group.SHADOW;
    }

    private static boolean isOverrideHidden(String name, int hiddenOverrides) {
        int index = name.startsWith(COLOR_TEXTURE_PREFIX)
                ? LumenTargets.parseBufferIndex(name.substring(COLOR_TEXTURE_PREFIX.length()))
                : LumenTargets.legacyColorBufferIndex(name);
        return isIndexBelow(index, LumenTargets.MAX_COLOR_BUFFERS) && (hiddenOverrides & 1 << index) != 0;
    }

    private static boolean declaresSampler(List<LumenProgram.SamplerUniform> samplers, String name) {
        for (LumenProgram.SamplerUniform sampler : samplers) {
            if (sampler.name().equals(name)) {
                return true;
            }
        }
        return false;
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

    private static String customTextureStage(LumenProgramKind.Group group) {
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

    private record ResolvedSources(int hiddenOverrides, List<LumenSamplerSource> sources) {
    }
}

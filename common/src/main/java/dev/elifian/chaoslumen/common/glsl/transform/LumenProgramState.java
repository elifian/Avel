package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class LumenProgramState {
    static final int COMPUTE_AND_STORAGE_GLSL_VERSION = 430;

    private final LumenProgramSource source;
    private final LumenTransformContext context;
    private final Map<String, String> customUniforms = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final Map<String, String> samplerTypes = new LinkedHashMap<>();
    private final Set<String> unknownUniforms = new LinkedHashSet<>();
    private final Map<String, Integer> outputs = new LinkedHashMap<>();
    private final boolean hasIntermediateStage;
    private final List<LumenShaderInjection> injections;
    private final boolean replacesAlbedo;
    private final boolean usesSurface;
    private final LumenLegacyVaryings legacyVaryings;

    LumenProgramState(LumenProgramSource source, LumenTransformContext context,
            Map<LumenShaderStage, List<Token>> tokensByStage) {
        this.source = source;
        this.context = context;
        this.hasIntermediateStage = tokensByStage.containsKey(LumenShaderStage.GEOMETRY)
                || tokensByStage.containsKey(LumenShaderStage.TESS_EVALUATION);
        this.injections = applicableInjections(context.injections());
        this.replacesAlbedo = this.injections.stream().anyMatch(LumenShaderInjection::replacesAlbedo);
        this.usesSurface = this.injections.stream().anyMatch(injection -> injection.hasHook(LumenShaderHook.SURFACE));
        collectCustomUniforms(context.customUniforms());
        this.legacyVaryings = LumenLegacyVaryings.find(tokensByStage);
        if (this.hasIntermediateStage && this.legacyVaryings.isReadByFragmentStage()) {
            this.warnings.add("legacy varyings (gl_Color/gl_FogFragCoord/gl_TexCoord) are not forwarded through "
                    + "geometry or tessellation stages");
        }
    }

    LumenProgramSource source() {
        return this.source;
    }

    LumenTransformContext context() {
        return this.context;
    }

    Map<String, String> customUniforms() {
        return this.customUniforms;
    }

    List<String> warnings() {
        return this.warnings;
    }

    List<String> errors() {
        return this.errors;
    }

    Map<String, String> constantOverrides() {
        return this.context.constantOverrides();
    }

    int maxGlslVersion() {
        return this.context.maxGlslVersion();
    }

    boolean supportsExplicitLocations() {
        return maxGlslVersion() >= LumenGlslTransformer.CORE_GLSL_VERSION;
    }

    boolean supportsVersion430() {
        return maxGlslVersion() >= COMPUTE_AND_STORAGE_GLSL_VERSION;
    }

    String outputLocationQualifier(int location) {
        return supportsExplicitLocations() ? "layout(location = " + location + ") " : "";
    }

    Map<String, String> samplerTypes() {
        return this.samplerTypes;
    }

    Set<String> unknownUniforms() {
        return this.unknownUniforms;
    }

    Map<String, Integer> outputs() {
        return this.outputs;
    }

    List<LumenShaderInjection> injections() {
        return this.injections;
    }

    boolean replacesAlbedo() {
        return this.replacesAlbedo;
    }

    boolean usesSurface() {
        return this.usesSurface;
    }

    LumenGbufferLayout gbuffer() {
        return this.context.gbuffer() == null ? LumenGbufferLayout.defaults() : this.context.gbuffer();
    }

    LumenLegacyVaryings legacyVaryings() {
        return this.legacyVaryings;
    }

    boolean writesSwayMotion() {
        return this.context.writesSwayMotion() && !this.hasIntermediateStage;
    }

    boolean isGbuffersProgram() {
        LumenProgramKind kind = this.context.kind();
        return kind != null && kind.isGbuffers();
    }

    boolean drawsTerrain() {
        for (LumenProgramKind kind = this.context.kind(); kind != null; kind = kind.fallback()) {
            if (kind == LumenProgramKind.GBUFFERS_TERRAIN || kind.isShadow()) {
                return true;
            }
        }
        return false;
    }

    boolean testsDepthEarly() {
        return declaresBindings() && !isAlphaTested() && OPAQUE_TERRAIN_KINDS.contains(this.context.kind());
    }

    boolean drawsVanillaEntities() {
        return this.context.vertexLayout() == LumenVertexLayouts.vanillaEntity();
    }

    boolean shadesSkyOrScreen() {
        LumenProgramKind kind = this.context.kind();
        return kind != null && (kind.drawsSky() || kind.group().isFullscreen());
    }

    boolean drawsForeignGeometryWithBaseProgram() {
        return LumenVertexLayouts.isAddon(this.context.vertexLayout()) && this.source.id().addonName() == null;
    }

    boolean drawsForeignTranslucentGeometry() {
        return drawsForeignGeometryWithBaseProgram() && this.context.kind() == LumenProgramKind.GBUFFERS_WATER;
    }

    boolean readsSceneDepth() {
        LumenProgramKind kind = this.context.kind();
        return kind != null && kind.group().isFullscreen();
    }

    boolean replacesVanillaGeometryShader() {
        LumenProgramKind kind = this.context.kind();
        return kind != null && (kind.isGbuffers() || kind.isShadow());
    }

    boolean isAlphaTested() {
        return this.context.isAlphaTested();
    }

    boolean forwardsVertexAlpha() {
        return replacesVanillaGeometryShader() && isAlphaTested() && !this.hasIntermediateStage && !drawsSodiumTerrain();
    }

    boolean forwardsEntityColor() {
        return replacesVanillaGeometryShader() && !this.hasIntermediateStage && !drawsSodiumTerrain();
    }

    boolean choosesAlbedoMipmapsPerVertex() {
        return drawsSodiumTerrain() && !this.hasIntermediateStage;
    }

    private boolean drawsSodiumTerrain() {
        LumenVertexLayout layout = this.context.vertexLayout();
        return layout != null && layout.isSodiumTerrain();
    }

    private List<LumenShaderInjection> applicableInjections(List<LumenShaderInjection> requested) {
        if (requested == null || requested.isEmpty()) {
            return List.of();
        }
        List<LumenShaderInjection> applicable = new ArrayList<>(requested.size());
        for (LumenShaderInjection injection : requested) {
            if (injection.isEmpty()) {
                continue;
            }
            if (this.hasIntermediateStage && !injection.varyings().isEmpty()) {
                this.warnings.add("injection with varyings " + injection.varyings().keySet()
                        + " skipped: the program has a geometry or tessellation stage");
                continue;
            }
            if (injection.hasHook(LumenShaderHook.SURFACE) && !canDecodeSurface()) {
                continue;
            }
            applicable.add(injection);
        }
        return applicable;
    }

    private boolean canDecodeSurface() {
        return isGbuffersProgram() && !shadesSkyOrScreen() && !this.hasIntermediateStage
                && this.context.vertexLayout() != null;
    }

    private void collectCustomUniforms(Map<String, String> requested) {
        if (requested == null) {
            return;
        }
        requested.forEach((name, type) -> {
            if (LumenFrameLayout.contains(name)) {
                this.warnings.add("custom uniform " + name + " shadows a LumenFrame value; the frame value is used");
            } else {
                this.customUniforms.put(name, type);
            }
        });
    }
}

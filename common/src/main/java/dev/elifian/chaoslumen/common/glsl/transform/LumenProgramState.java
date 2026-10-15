package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslTypes;
import dev.elifian.chaoslumen.common.glsl.transform.rewrite.LumenLegacyVaryings;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LumenProgramState {
    private static final Set<LumenProgramKind> OPAQUE_TERRAIN_KINDS = Set.of(LumenProgramKind.GBUFFERS_TERRAIN,
            LumenProgramKind.GBUFFERS_TERRAIN_SOLID, LumenProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP,
            LumenProgramKind.GBUFFERS_TERRAIN_CUTOUT);
    static final int COMPUTE_AND_STORAGE_GLSL_VERSION = 430;
    private static final int FIRST_SAMPLER_BINDING = 2;
    private static final int FIRST_IMAGE_BINDING = 0;

    private final LumenProgramSource source;
    private final LumenTransformContext context;
    private final Map<String, String> customUniforms = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final Map<String, String> samplerTypes = new LinkedHashMap<>();
    private final Set<String> unknownUniforms = new LinkedHashSet<>();
    private final Map<String, Integer> outputs = new LinkedHashMap<>();
    private final Map<String, Integer> samplerBindings = new LinkedHashMap<>();
    private final Map<String, Integer> imageBindings = new LinkedHashMap<>();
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
        if (source.directives().declaresBindings()) {
            source.directives().boundResources().values().forEach(resource -> {
                this.samplerTypes.put(resource.uniform(), resource.type());
                binding(resource.uniform(), resource.type());
            });
        }
        this.legacyVaryings = LumenLegacyVaryings.find(tokensByStage);
        if (this.hasIntermediateStage && this.legacyVaryings.isReadByFragmentStage()) {
            this.warnings.add("legacy varyings (gl_Color/gl_FogFragCoord/gl_TexCoord) are not forwarded through "
                    + "geometry or tessellation stages");
        }
    }

    public LumenProgramSource source() {
        return this.source;
    }

    public LumenTransformContext context() {
        return this.context;
    }

    public Map<String, String> customUniforms() {
        return this.customUniforms;
    }

    List<String> warnings() {
        return this.warnings;
    }

    List<String> errors() {
        return this.errors;
    }

    public Map<String, String> constantOverrides() {
        return this.context.constantOverrides();
    }

    public int maxGlslVersion() {
        return this.context.maxGlslVersion();
    }

    public boolean supportsExplicitLocations() {
        return maxGlslVersion() >= LumenGlslTransformer.CORE_GLSL_VERSION;
    }

    public boolean supportsVersion430() {
        return maxGlslVersion() >= COMPUTE_AND_STORAGE_GLSL_VERSION;
    }

    public String outputLocationQualifier(int location) {
        return supportsExplicitLocations() ? "layout(location = " + location + ") " : "";
    }

    public Map<String, String> samplerTypes() {
        return this.samplerTypes;
    }

    boolean declaresBindings() {
        return this.source.directives().declaresBindings();
    }

    Map<String, Integer> bindings() {
        Map<String, Integer> bindings = new LinkedHashMap<>(this.samplerBindings);
        bindings.putAll(this.imageBindings);
        return Collections.unmodifiableMap(bindings);
    }

    public int binding(String uniform, String type) {
        if (LumenGlslTypes.isImage(type)) {
            return this.imageBindings.computeIfAbsent(uniform,
                    unbound -> FIRST_IMAGE_BINDING + this.imageBindings.size());
        }
        return this.samplerBindings.computeIfAbsent(uniform,
                unbound -> FIRST_SAMPLER_BINDING + this.samplerBindings.size());
    }

    public Set<String> unknownUniforms() {
        return this.unknownUniforms;
    }

    public Map<String, Integer> outputs() {
        return this.outputs;
    }

    public List<LumenShaderInjection> injections() {
        return this.injections;
    }

    public boolean replacesAlbedo() {
        return this.replacesAlbedo;
    }

    public boolean usesSurface() {
        return this.usesSurface;
    }

    public LumenGbufferLayout gbuffer() {
        return this.context.gbuffer() == null ? LumenGbufferLayout.defaults() : this.context.gbuffer();
    }

    public LumenLegacyVaryings legacyVaryings() {
        return this.legacyVaryings;
    }

    public boolean writesSwayMotion() {
        return this.context.writesSwayMotion() && !this.hasIntermediateStage;
    }

    public boolean isGbuffersProgram() {
        LumenProgramKind kind = this.context.kind();
        return kind != null && kind.isGbuffers();
    }

    public boolean drawsTerrain() {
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

    public boolean drawsVanillaEntities() {
        return this.context.vertexLayout() == LumenVertexLayouts.vanillaEntity();
    }

    public boolean shadesSkyOrScreen() {
        LumenProgramKind kind = this.context.kind();
        return kind != null && (kind.drawsSky() || kind.group().isFullscreen());
    }

    public boolean drawsForeignGeometryWithBaseProgram() {
        return LumenVertexLayouts.isAddon(this.context.vertexLayout()) && this.source.id().addonName() == null;
    }

    public boolean drawsForeignTranslucentGeometry() {
        return drawsForeignGeometryWithBaseProgram() && this.context.kind() == LumenProgramKind.GBUFFERS_WATER;
    }

    public boolean readsSceneDepth() {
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

    public boolean forwardsVertexAlpha() {
        return replacesVanillaGeometryShader() && isAlphaTested() && !this.hasIntermediateStage
                && !drawsSodiumTerrain();
    }

    public boolean forwardsEntityColor() {
        return replacesVanillaGeometryShader() && !this.hasIntermediateStage && !drawsSodiumTerrain();
    }

    public boolean choosesAlbedoMipmapsPerVertex() {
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

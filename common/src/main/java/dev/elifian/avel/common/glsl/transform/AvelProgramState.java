package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelLegacyVaryings;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelProgramState {
    private static final Set<AvelProgramKind> OPAQUE_TERRAIN_KINDS = Set.of(AvelProgramKind.GBUFFERS_TERRAIN, AvelProgramKind.GBUFFERS_TERRAIN_SOLID, AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP, AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT);
    static final int COMPUTE_AND_STORAGE_GLSL_VERSION = 430;
    private static final int FIRST_SAMPLER_BINDING = 2;
    private static final int FIRST_IMAGE_BINDING = 0;

    private final AvelProgramSource source;
    private final AvelTransformContext context;
    private final Map<String, String> customUniforms = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final Map<String, String> samplerTypes = new LinkedHashMap<>();
    private final Set<String> unknownUniforms = new LinkedHashSet<>();
    private final Map<String, Integer> outputs = new LinkedHashMap<>();
    private final Map<String, Integer> samplerBindings = new LinkedHashMap<>();
    private final Map<String, Integer> imageBindings = new LinkedHashMap<>();
    private final boolean hasIntermediateStage;
    private final List<AvelShaderInjection> injections;
    private final boolean replacesAlbedo;
    private final boolean usesSurface;
    private final AvelLegacyVaryings legacyVaryings;
    private int nextSamplerBinding = FIRST_SAMPLER_BINDING;

    AvelProgramState(AvelProgramSource source, AvelTransformContext context, Map<AvelShaderStage, List<Token>> tokensByStage) {
        this.source = source;
        this.context = context;
        this.hasIntermediateStage = tokensByStage.containsKey(AvelShaderStage.GEOMETRY) || tokensByStage.containsKey(AvelShaderStage.TESS_EVALUATION);
        this.injections = applicableInjections(context.injections());
        this.replacesAlbedo = this.injections.stream().anyMatch(AvelShaderInjection::replacesAlbedo);
        this.usesSurface = this.injections.stream().anyMatch(injection -> injection.hasHook(AvelShaderHook.SURFACE));
        collectCustomUniforms(context.customUniforms());
        if (source.directives().declaresBindings()) {
            source.directives().boundResources().values().forEach(resource -> {
                this.samplerTypes.put(resource.uniform(), resource.type());
                binding(resource.uniform(), resource.type());
            });
        }
        this.legacyVaryings = AvelLegacyVaryings.find(tokensByStage);
        if (this.hasIntermediateStage && this.legacyVaryings.isReadByFragmentStage()) {
            this.warnings.add("legacy varyings (gl_Color/gl_FogFragCoord/gl_TexCoord) are not forwarded through geometry or tessellation stages");
        }
    }

    public AvelProgramSource source() {
        return this.source;
    }

    public AvelTransformContext context() {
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
        return maxGlslVersion() >= AvelGlslTransformer.CORE_GLSL_VERSION;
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
        if (AvelGlslTypes.isImage(type)) {
            return this.imageBindings.computeIfAbsent(uniform, unbound -> FIRST_IMAGE_BINDING + this.imageBindings.size());
        }
        return this.samplerBindings.computeIfAbsent(uniform, unbound -> claimSamplerBinding());
    }

    private int claimSamplerBinding() {
        AvelVertexLayout layout = this.context.vertexLayout();
        int callerUnits = layout == null ? AvelVertexLayout.NO_CALLER_TEXTURE_UNITS : layout.callerTextureUnits();
        while (this.nextSamplerBinding < Integer.SIZE && (callerUnits >>> this.nextSamplerBinding & 1) != 0) this.nextSamplerBinding++;
        return this.nextSamplerBinding++;
    }

    public Set<String> unknownUniforms() {
        return this.unknownUniforms;
    }

    public Map<String, Integer> outputs() {
        return this.outputs;
    }

    public List<AvelShaderInjection> injections() {
        return this.injections;
    }

    public boolean replacesAlbedo() {
        return this.replacesAlbedo;
    }

    public boolean usesSurface() {
        return this.usesSurface;
    }

    public AvelGbufferLayout gbuffer() {
        return this.context.gbuffer() == null ? AvelGbufferLayout.defaults() : this.context.gbuffer();
    }

    public AvelLegacyVaryings legacyVaryings() {
        return this.legacyVaryings;
    }

    public boolean writesSwayMotion() {
        return this.context.writesSwayMotion() && !this.hasIntermediateStage;
    }

    public boolean isGbuffersProgram() {
        AvelProgramKind kind = this.context.kind();
        return kind != null && kind.isGbuffers();
    }

    public boolean drawsTerrain() {
        for (AvelProgramKind kind = this.context.kind(); kind != null; kind = kind.fallback()) {
            if (kind == AvelProgramKind.GBUFFERS_TERRAIN || kind.isShadow()) return true;
        }
        return false;
    }

    boolean testsDepthEarly() {
        return declaresBindings() && !isAlphaTested() && !fadesIntoForeignGeometry() && !AvelVertexLayouts.isAddon(this.context.vertexLayout()) && OPAQUE_TERRAIN_KINDS.contains(this.context.kind());
    }

    public boolean drawsVanillaEntities() {
        return this.context.vertexLayout() == AvelVertexLayouts.vanillaEntity();
    }

    public boolean shadesSkyOrScreen() {
        AvelProgramKind kind = this.context.kind();
        return kind != null && (kind.drawsSky() || kind.group().isFullscreen());
    }

    public boolean drawsForeignGeometryWithBaseProgram() {
        return AvelVertexLayouts.isAddon(this.context.vertexLayout()) && this.source.id().addonName() == null;
    }

    public boolean drawsForeignSceneGeometry() {
        return drawsForeignGeometryWithBaseProgram() && isGbuffersProgram();
    }

    public String foreignFragment() {
        return drawsForeignSceneGeometry() && !this.hasIntermediateStage ? AvelVertexLayouts.addonFragment(this.context.vertexLayout()) : "";
    }

    public boolean fadesIntoForeignGeometry() {
        boolean isFaded = drawsSodiumTerrain() || AvelVertexLayouts.isVanillaBlock(this.context.vertexLayout());
        return isGbuffersProgram() && isFaded && !this.hasIntermediateStage && AvelVertexLayouts.hasAddons();
    }

    public boolean hidesBehindVanillaColumns() {
        return drawsForeignSceneGeometry() && !this.hasIntermediateStage;
    }

    public boolean readsSceneDepth() {
        AvelProgramKind kind = this.context.kind();
        return kind != null && kind.group().isFullscreen();
    }

    public String frameMemberReadInstead(String name) {
        if (name.equals(AvelStagePrelude.ENTITY_COLOR_UNIFORM) && forwardsEntityColor()) return AvelStagePrelude.ENTITY_COLOR;
        if (drawsForeignSceneGeometry()) {
            String drawMember = AvelFrameLayout.foreignGeometryOverridable(name);
            if (drawMember != null) return drawMember;
        }
        if (readsSceneDepth()) {
            String sceneMember = AvelFrameLayout.sceneDepthOverridable(name);
            if (sceneMember != null) return sceneMember;
        }
        String skyProgramMember = AvelFrameLayout.skyProgramOverridable(name);
        boolean readsSkySun = skyProgramMember != null && shadesSkyOrScreen();
        return readsSkySun ? skyProgramMember : AvelFrameLayout.overridable(name);
    }

    boolean replacesVanillaGeometryShader() {
        AvelProgramKind kind = this.context.kind();
        return kind != null && (kind.isGbuffers() || kind.isShadow());
    }

    boolean isAlphaTested() {
        return this.context.isAlphaTested();
    }

    public boolean forwardsVertexAlpha() {
        return replacesVanillaGeometryShader() && isAlphaTested() && !this.hasIntermediateStage && !drawsSodiumTerrain();
    }

    public boolean forwardsEntityColor() {
        return replacesVanillaGeometryShader() && !this.hasIntermediateStage && !drawsSodiumTerrain();
    }

    public boolean choosesAlbedoMipmapsPerVertex() {
        return drawsSodiumTerrain() && !this.hasIntermediateStage;
    }

    public boolean layoutDeclaresAttribute(String name) {
        AvelVertexLayout layout = this.context.vertexLayout();
        return layout != null && layout.attributes().contains(name);
    }

    private boolean drawsSodiumTerrain() {
        AvelVertexLayout layout = this.context.vertexLayout();
        return layout != null && layout.isSodiumTerrain();
    }

    private List<AvelShaderInjection> applicableInjections(List<AvelShaderInjection> requested) {
        if (requested == null || requested.isEmpty()) return List.of();
        List<AvelShaderInjection> applicable = new ArrayList<>(requested.size());
        for (AvelShaderInjection injection : requested) {
            if (injection.isEmpty()) continue;
            if (this.hasIntermediateStage && !injection.varyings().isEmpty()) {
                this.warnings.add("injection with varyings " + injection.varyings().keySet() + " skipped: the program has a geometry or tessellation stage");
                continue;
            }
            if (injection.hasHook(AvelShaderHook.SURFACE) && !canDecodeSurface()) continue;
            applicable.add(injection);
        }
        return applicable;
    }

    private boolean canDecodeSurface() {
        return isGbuffersProgram() && !shadesSkyOrScreen() && !this.hasIntermediateStage && this.context.vertexLayout() != null;
    }

    private void collectCustomUniforms(Map<String, String> requested) {
        if (requested == null) return;
        requested.forEach((name, type) -> {
            if (AvelFrameLayout.contains(name)) {
                this.warnings.add("custom uniform " + name + " shadows an AvelFrame value; the frame value is used");
            } else {
                this.customUniforms.put(name, type);
            }
        });
    }
}

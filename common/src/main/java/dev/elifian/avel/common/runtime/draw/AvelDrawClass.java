package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelDrawFlag;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.DrawPass;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.host.AvelRuntime.TerrainLayer;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Geometry class and draw kind of a host batch, from the program kind the host's render type requests. The importer
 * names the kind each class and draw kind draws with; this is its inverse, so the scene draw picks the program the
 * render type asked for.
 */
public final class AvelDrawClass {
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final String LIGHTMAP_ATTRIBUTE = "UV2";
    private static final String NORMAL_ATTRIBUTE = "Normal";
    private static final String POSITION_ATTRIBUTE = "Position";
    private static final char NAMESPACE_SEPARATOR = ':';
    /** Samplers every vanilla program binds: the texture, the overlay and the lightmap. */
    private static final List<String> HOST_SAMPLERS = List.of("Sampler0", "Sampler1", "Sampler2");
    private static final AvelGraphGeometry[] NO_CLASSES = new AvelGraphGeometry[0];
    /** Classes drawn in each phase, main class first; particles depend on the deferred passes and are picked apart. */
    private static final Map<AvelWorldPhase, AvelGraphGeometry[]> CLASSES_OF_PHASE = classesOfPhase();
    private static final AvelGraphGeometry[] PARTICLES_BEFORE_DEFERRED = {AvelGraphGeometry.OPAQUE_PARTICLES, AvelGraphGeometry.EARLY_PARTICLES};
    private static final AvelGraphGeometry[] PARTICLES_AFTER_DEFERRED = {AvelGraphGeometry.PARTICLES};
    /** First class drawn into the shadow map with each shadow kind. */
    private static final Map<AvelProgramKind, AvelGraphGeometry> SHADOW_CLASSES = shadowClasses();

    private AvelDrawClass() {
    }

    /**
     * Program kind a vanilla shader asks for in a phase, before the shadow mapping; null when the shader keeps vanilla.
     *
     * @param providedFamily family a core shader or provider declares for the shader, which wins over its name
     * @param readsOnlyHostInputs whether the shader binds nothing beyond {@link #readsOnlyHostInputs}; a mod shader that does
     *     keeps its program, since the class program drawing in its place sees only the attributes and the host inputs
     */
    static @Nullable AvelProgramKind requestedKind(String shaderName, @Nullable AvelProgramFamily providedFamily, List<String> attributes, boolean readsOnlyHostInputs, AvelWorldPhase phase, DrawPass drawPass) {
        AvelProgramKind kind = providedFamily != null ? AvelVanillaShaderMap.kind(providedFamily, phase) : AvelVanillaShaderMap.kind(shaderName, phase);
        boolean isModModel = kind == null && readsOnlyHostInputs && shaderName.indexOf(NAMESPACE_SEPARATOR) >= 0;
        if (isModModel && drawPass != DrawPass.SHADOW && drawsModModel(attributes)) kind = AvelVanillaShaderMap.modModelKind(phase);
        if (isModModel && drawPass == DrawPass.SHADOW && castsModShadow(attributes, phase)) return AvelProgramKind.GBUFFERS_ENTITIES;
        boolean isParticleDrawAfterDeferred = kind == AvelProgramKind.GBUFFERS_PARTICLES && drawPass == DrawPass.GBUFFERS_AFTER_DEFERRED;
        return isParticleDrawAfterDeferred ? AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT : kind;
    }

    /**
     * Interns the key of a vanilla shader's batches in a phase, or returns null when the shader keeps vanilla there.
     *
     * @param hasDeferredRun whether the deferred passes of this frame have run
     */
    static @Nullable AvelDrawKey vanillaKey(String shaderName, AvelVanillaShader shader, AvelWorldPhase phase, DrawPass drawPass, boolean hasDeferredRun) {
        AvelProgramKind requested = requestedKind(shaderName, shader.providedFamily(), shader.classAttributes(), shader.readsOnlyHostInputs(), phase, drawPass);
        if (requested == null) return null;
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        AvelGraphGeometry geometry = geometry(requested, phase, isShadowPass, hasDeferredRun);
        if (geometry == null) return null;
        AvelAlphaTest alphaTest = AvelVanillaShaderMap.alphaTest(shaderName, phase, isShadowPass);
        // The shader's own format says whether it samples a texture: a mod draw layout names its coordinates its own way.
        boolean hasUv0 = shader.classAttributes().contains(UV0_ATTRIBUTE);
        return AvelDrawKey.of(geometry, AvelVanillaShaderMap.family(requested), drawKind(requested, geometry, isShadowPass), shader.layout(), alphaTest, shader.shaderInjections(), hasUv0, shader.layout().attributes().contains(LIGHTMAP_ATTRIBUTE));
    }

    /**
     * Interns the key of batches a host draws with a class's own program, hosts that know their class rather than a render
     * type: Sodium and DH terrain, DH addon sources, ChaosLib effects. Call once per host object and keep the key.
     *
     * @param injections injections the host adds on top of the family's providers, empty for all but ChaosLib effects
     */
    public static AvelDrawKey classKey(AvelGraphGeometry geometry, AvelVertexLayout layout, AvelAlphaTest alphaTest, List<AvelShaderInjection> injections, boolean hasUv0, boolean hasLight) {
        return AvelDrawKey.of(geometry, AvelVanillaShaderMap.family(AvelIrisGraphImporter.sceneKind(geometry)), null, layout, alphaTest, injections, hasUv0, hasLight);
    }

    /** Interns the key of a terrain layer's batches in a terrain vertex layout. */
    public static AvelDrawKey terrainKey(TerrainLayer layer, AvelVertexLayout layout) {
        return classKey(terrainGeometry(layer), layout, terrainAlphaTest(layer), List.of(), true, true);
    }

    /** Interns the key of a geometry source's batches of a terrain layer in the far class that layer draws in. */
    public static AvelDrawKey farKey(TerrainLayer layer, AvelVertexLayout layout) {
        AvelGraphGeometry far = terrainGeometry(layer).isTranslucent() ? AvelGraphGeometry.FAR_WATER : AvelGraphGeometry.FAR_TERRAIN;
        return classKey(far, layout, terrainAlphaTest(layer), List.of(), true, true);
    }

    /**
     * Class a batch requesting the kind belongs to: in the shadow pass the class the shadow kind is mapped from, otherwise
     * the first class of the phase that draws the kind as its own or as a sub-program, else the phase's main class.
     *
     * @param hasDeferredRun whether the deferred passes of this frame have run, which splits the particle classes
     * @return null outside the phases that draw world geometry
     */
    public static @Nullable AvelGraphGeometry geometry(AvelProgramKind requested, AvelWorldPhase phase, boolean isShadowPass, boolean hasDeferredRun) {
        if (isShadowPass) {
            AvelGraphGeometry caster = SHADOW_CLASSES.get(AvelVanillaShaderMap.shadowKind(requested));
            if (caster != null) return caster;
        }
        AvelGraphGeometry[] classes = phase == AvelWorldPhase.PARTICLES ? hasDeferredRun ? PARTICLES_AFTER_DEFERRED : PARTICLES_BEFORE_DEFERRED : CLASSES_OF_PHASE.getOrDefault(phase, NO_CLASSES);
        if (classes.length == 0) return null;
        for (AvelGraphGeometry geometry : classes) {
            if (AvelIrisGraphImporter.sceneKind(geometry) == requested) return geometry;
        }
        for (AvelGraphGeometry geometry : classes) {
            if (AvelIrisGraphImporter.subKinds(geometry).contains(requested)) return geometry;
        }
        return classes[0];
    }

    /**
     * Draw kind of a batch inside its class, or null when the batch draws with the class's own program. Basic batches keep
     * theirs: an Iris pack draws them in its line draw, with the gbuffers_basic sub-draw.
     */
    public static @Nullable AvelGraphDrawKind drawKind(AvelProgramKind requested, AvelGraphGeometry geometry, boolean isShadowPass) {
        if (isShadowPass) return null;
        if (AvelIrisGraphImporter.sceneKind(geometry) == requested && geometry != AvelGraphGeometry.BASIC) return null;
        return AvelIrisGraphImporter.drawKind(requested);
    }

    /** Shaders a mod draws into the shadow pass without a kind of their own write the shadow depth vanilla turned off. */
    static boolean writesShadowDepth(String shaderName, @Nullable AvelProgramFamily providedFamily, AvelWorldPhase phase, DrawPass drawPass) {
        return drawPass == DrawPass.SHADOW && providedFamily == null && AvelVanillaShaderMap.kind(shaderName, phase) == null;
    }

    /** Draw flags a vanilla shader's batches carry whatever program draws them. */
    static int drawFlags(String shaderName) {
        return AvelVanillaShaderMap.ignoresVertexAlpha(shaderName) ? AvelDrawFlag.OPAQUE_VERTEX_ALPHA.mask() : AvelDrawFlag.NO_FLAGS;
    }

    public static AvelGraphGeometry terrainGeometry(TerrainLayer layer) {
        return switch (layer) {
            case SOLID -> AvelGraphGeometry.TERRAIN_SOLID;
            case CUTOUT_MIPPED -> AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED;
            case CUTOUT -> AvelGraphGeometry.TERRAIN_CUTOUT;
            case TRANSLUCENT -> AvelGraphGeometry.TERRAIN_TRANSLUCENT;
            case TRIPWIRE -> AvelGraphGeometry.TRIPWIRE;
        };
    }

    /** Alpha test the host applies to a terrain layer; a pack {@code alphaTest} directive replaces it in the program. */
    public static AvelAlphaTest terrainAlphaTest(TerrainLayer layer) {
        return layer == TerrainLayer.CUTOUT || layer == TerrainLayer.CUTOUT_MIPPED ? AvelAlphaTest.CUTOUT : AvelAlphaTest.OFF;
    }

    /**
     * Whether a shader binds only uniforms (uniform blocks on the pipeline host) and samplers the game gives every program.
     * Anything else is data its own program reads, bone or instance buffers for one, which a class program cannot.
     */
    static boolean readsOnlyHostInputs(AvelCoreProgram.Host host, Collection<String> bindings) {
        Set<String> provided = new HashSet<>(HOST_SAMPLERS);
        for (AvelCoreProgram.HostUniform uniform : host.uniforms()) provided.add(host == AvelCoreProgram.Host.PIPELINE ? uniform.block() : uniform.name());
        return provided.containsAll(bindings);
    }

    private static boolean castsModShadow(List<String> attributes, AvelWorldPhase phase) {
        boolean isEntityPhase = phase == AvelWorldPhase.ENTITIES || phase == AvelWorldPhase.BLOCK_ENTITIES;
        return isEntityPhase && attributes.contains(POSITION_ATTRIBUTE) && attributes.contains(UV0_ATTRIBUTE);
    }

    private static boolean drawsModModel(List<String> attributes) {
        return attributes.contains(POSITION_ATTRIBUTE) && attributes.contains(UV0_ATTRIBUTE) && attributes.contains(LIGHTMAP_ATTRIBUTE) && attributes.contains(NORMAL_ATTRIBUTE);
    }

    private static Map<AvelWorldPhase, AvelGraphGeometry[]> classesOfPhase() {
        Map<AvelWorldPhase, AvelGraphGeometry[]> classes = new EnumMap<>(AvelWorldPhase.class);
        classes.put(AvelWorldPhase.SKY, new AvelGraphGeometry[] {AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL});
        classes.put(AvelWorldPhase.TERRAIN_OPAQUE, new AvelGraphGeometry[] {AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT});
        classes.put(AvelWorldPhase.ENTITIES, new AvelGraphGeometry[] {AvelGraphGeometry.ENTITIES, AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC, AvelGraphGeometry.LIGHTNING});
        classes.put(AvelWorldPhase.BLOCK_ENTITIES, new AvelGraphGeometry[] {AvelGraphGeometry.BLOCK_ENTITIES, AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC});
        classes.put(AvelWorldPhase.DESTROY_OVERLAY, new AvelGraphGeometry[] {AvelGraphGeometry.DESTROY_OVERLAY});
        classes.put(AvelWorldPhase.HAND, new AvelGraphGeometry[] {AvelGraphGeometry.HAND_SOLID});
        classes.put(AvelWorldPhase.ENTITIES_TRANSLUCENT, new AvelGraphGeometry[] {AvelGraphGeometry.TRANSLUCENT_ENTITIES, AvelGraphGeometry.LIGHTNING});
        classes.put(AvelWorldPhase.TERRAIN_TRANSLUCENT, new AvelGraphGeometry[] {AvelGraphGeometry.TERRAIN_TRANSLUCENT});
        classes.put(AvelWorldPhase.TRIPWIRE, new AvelGraphGeometry[] {AvelGraphGeometry.TRIPWIRE});
        classes.put(AvelWorldPhase.CLOUDS, new AvelGraphGeometry[] {AvelGraphGeometry.CLOUDS});
        classes.put(AvelWorldPhase.WEATHER, new AvelGraphGeometry[] {AvelGraphGeometry.WEATHER});
        classes.put(AvelWorldPhase.WORLD_BORDER, new AvelGraphGeometry[] {AvelGraphGeometry.WORLD_BORDER});
        classes.put(AvelWorldPhase.HAND_TRANSLUCENT, new AvelGraphGeometry[] {AvelGraphGeometry.HAND_TRANSLUCENT});
        return classes;
    }

    private static Map<AvelProgramKind, AvelGraphGeometry> shadowClasses() {
        Map<AvelProgramKind, AvelGraphGeometry> classes = new EnumMap<>(AvelProgramKind.class);
        for (AvelGraphGeometry geometry : AvelGraphGeometry.values()) {
            AvelProgramKind kind = AvelIrisGraphImporter.shadowKind(geometry);
            if (kind != null) classes.putIfAbsent(kind, geometry);
        }
        return classes;
    }
}

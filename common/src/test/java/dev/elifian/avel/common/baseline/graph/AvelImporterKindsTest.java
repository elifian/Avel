package dev.elifian.avel.common.baseline.graph;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * The importer's scene draw holds the union of accesses of the program kinds the runtime may pick for a geometry
 * class. The runtime picks by (vanilla shader name, phase); kinds a mod forces through a provided family are not covered in AvelDrawClass.requestedKind, so
 * every kind that map can return in a phase must be among the importer's kinds of the geometry drawn in that phase.
 */
final class AvelImporterKindsTest {
    private static final List<String> CORE_SHADERS = List.of("position", "position_color", "position_color_lightmap", "position_color_tex_lightmap", "position_tex", "position_tex_color", "position_tex_color_normal", "position_tex_lightmap_color", "particle", "rendertype_solid", "rendertype_cutout_mipped", "rendertype_cutout", "rendertype_translucent", "rendertype_translucent_moving_block", "rendertype_translucent_no_crumbling", "rendertype_armor_cutout_no_cull", "rendertype_entity_solid", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull", "rendertype_entity_cutout_no_cull_z_offset", "rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull", "rendertype_entity_translucent", "rendertype_entity_translucent_emissive", "rendertype_entity_smooth_cutout", "rendertype_beacon_beam", "rendertype_entity_decal", "rendertype_entity_no_outline", "rendertype_entity_shadow", "rendertype_entity_alpha", "rendertype_eyes", "rendertype_energy_swirl", "rendertype_leash", "rendertype_water_mask", "rendertype_outline", "rendertype_armor_glint", "rendertype_armor_entity_glint", "rendertype_glint_translucent", "rendertype_glint", "rendertype_entity_glint", "rendertype_entity_glint_direct", "rendertype_text", "rendertype_text_background", "rendertype_text_intensity", "rendertype_text_see_through", "rendertype_text_background_see_through", "rendertype_text_intensity_see_through", "rendertype_lightning", "rendertype_tripwire", "rendertype_end_portal", "rendertype_end_gateway", "rendertype_clouds", "rendertype_lines", "rendertype_crumbling", "rendertype_breeze_wind");

    /**
     * Shader names map to kinds without regard to the phase, so most pairs of the full sweep never occur. These do:
     * falling and moving blocks draw terrain render types in the entity phases, translucent entity shaders draw block
     * entities and the hand, and untextured-lit quads such as the world border use position_tex shaders.
     */
    private static final Map<AvelWorldPhase, Set<AvelProgramKind>> REALISTIC = Map.of(
            AvelWorldPhase.ENTITIES, EnumSet.of(AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT, AvelProgramKind.GBUFFERS_TERRAIN_SOLID, AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT, AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP, AvelProgramKind.GBUFFERS_WATER, AvelProgramKind.GBUFFERS_TEXTURED),
            AvelWorldPhase.BLOCK_ENTITIES, EnumSet.of(AvelProgramKind.GBUFFERS_BLOCK_TRANSLUCENT, AvelProgramKind.GBUFFERS_WATER, AvelProgramKind.GBUFFERS_TEXTURED),
            AvelWorldPhase.HAND, EnumSet.of(AvelProgramKind.GBUFFERS_HAND_WATER, AvelProgramKind.GBUFFERS_TEXTURED),
            AvelWorldPhase.ENTITIES_TRANSLUCENT, EnumSet.of(AvelProgramKind.GBUFFERS_ENTITIES));

    private static final Map<AvelWorldPhase, List<AvelGraphGeometry>> GEOMETRY_OF_PHASE = geometryOfPhase();

    @Test
    void importerKindsCoverTheKindsTheRuntimeCanPickPerPhase() throws Exception {
        StringBuilder gaps = new StringBuilder();
        for (Map.Entry<AvelWorldPhase, List<AvelGraphGeometry>> entry : GEOMETRY_OF_PHASE.entrySet()) {
            Set<AvelProgramKind> importer = EnumSet.noneOf(AvelProgramKind.class);
            for (AvelGraphGeometry geometry : entry.getValue()) importer.addAll(importerKinds(geometry));
            Set<AvelProgramKind> missing = EnumSet.copyOf(runtimeKinds(entry.getKey()));
            missing.retainAll(REALISTIC.getOrDefault(entry.getKey(), Set.of()));
            missing.removeAll(importer);
            if (!missing.isEmpty()) gaps.append(entry.getKey()).append(" missing ").append(new TreeSet<>(missing)).append('\n');
        }
        assertTrue(gaps.isEmpty(), "kinds the runtime picks in real play that the importer's scene draw does not hold:\n" + gaps);
    }

    @Test
    void importerShadowKindsCoverTheKindsTheShadowPassCanPick() throws Exception {
        Set<AvelProgramKind> importer = EnumSet.noneOf(AvelProgramKind.class);
        for (AvelGraphGeometry geometry : AvelGraphGeometry.values()) {
            AvelProgramKind kind = importerShadowKind(geometry);
            if (kind != null) importer.add(kind);
        }
        Set<AvelProgramKind> runtime = EnumSet.of(AvelProgramKind.SHADOW_SOLID, AvelProgramKind.SHADOW_CUTOUT, AvelProgramKind.SHADOW_WATER);
        for (AvelWorldPhase phase : EnumSet.of(AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.TERRAIN_TRANSLUCENT)) {
            for (AvelProgramKind kind : runtimeKinds(phase)) runtime.add(AvelVanillaShaderMap.shadowKind(kind));
            runtime.add(AvelVanillaShaderMap.shadowKind(AvelProgramKind.GBUFFERS_ENTITIES));
        }
        // The bare SHADOW program is the importer's fallback inside the opaque caster node, not a geometry mapping.
        runtime.remove(AvelProgramKind.SHADOW);
        runtime.removeAll(importer);
        assertTrue(runtime.isEmpty(), "shadow kinds the runtime can pick that no geometry of the importer maps to: " + runtime);
    }

    private static Set<AvelProgramKind> runtimeKinds(AvelWorldPhase phase) {
        Set<AvelProgramKind> kinds = EnumSet.noneOf(AvelProgramKind.class);
        for (String shader : CORE_SHADERS) {
            AvelProgramKind kind = AvelVanillaShaderMap.kind(shader, phase);
            if (kind != null) kinds.add(kind);
        }
        AvelProgramKind model = AvelVanillaShaderMap.modModelKind(phase);
        if (model != null) kinds.add(model);
        return kinds;
    }

    private static Set<AvelProgramKind> importerKinds(AvelGraphGeometry geometry) throws Exception {
        Set<AvelProgramKind> kinds = EnumSet.noneOf(AvelProgramKind.class);
        kinds.add((AvelProgramKind) importerMethod("sceneKind").invoke(null, geometry));
        kinds.addAll(subKindsOf(geometry));
        return kinds;
    }

    @SuppressWarnings("unchecked")
    private static List<AvelProgramKind> subKindsOf(AvelGraphGeometry geometry) throws Exception {
        return (List<AvelProgramKind>) importerMethod("subKinds").invoke(null, geometry);
    }

    private static AvelProgramKind importerShadowKind(AvelGraphGeometry geometry) throws Exception {
        return (AvelProgramKind) importerMethod("shadowKind").invoke(null, geometry);
    }

    private static Method importerMethod(String name) throws Exception {
        Method method = AvelIrisGraphImporter.class.getDeclaredMethod(name, AvelGraphGeometry.class);
        method.setAccessible(true);
        return method;
    }

    private static Map<AvelWorldPhase, List<AvelGraphGeometry>> geometryOfPhase() {
        Map<AvelWorldPhase, List<AvelGraphGeometry>> phases = new EnumMap<>(AvelWorldPhase.class);
        phases.put(AvelWorldPhase.SKY, List.of(AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL));
        phases.put(AvelWorldPhase.ENTITIES, List.of(AvelGraphGeometry.ENTITIES, AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC, AvelGraphGeometry.LIGHTNING));
        phases.put(AvelWorldPhase.BLOCK_ENTITIES, List.of(AvelGraphGeometry.BLOCK_ENTITIES, AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC));
        phases.put(AvelWorldPhase.DESTROY_OVERLAY, List.of(AvelGraphGeometry.DESTROY_OVERLAY));
        phases.put(AvelWorldPhase.PARTICLES, List.of(AvelGraphGeometry.OPAQUE_PARTICLES, AvelGraphGeometry.EARLY_PARTICLES, AvelGraphGeometry.PARTICLES));
        phases.put(AvelWorldPhase.HAND, List.of(AvelGraphGeometry.HAND_SOLID));
        phases.put(AvelWorldPhase.ENTITIES_TRANSLUCENT, List.of(AvelGraphGeometry.TRANSLUCENT_ENTITIES, AvelGraphGeometry.LIGHTNING));
        phases.put(AvelWorldPhase.TERRAIN_TRANSLUCENT, List.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT));
        phases.put(AvelWorldPhase.TRIPWIRE, List.of(AvelGraphGeometry.TRIPWIRE));
        phases.put(AvelWorldPhase.CLOUDS, List.of(AvelGraphGeometry.CLOUDS));
        phases.put(AvelWorldPhase.WEATHER, List.of(AvelGraphGeometry.WEATHER));
        phases.put(AvelWorldPhase.WORLD_BORDER, List.of(AvelGraphGeometry.WORLD_BORDER));
        phases.put(AvelWorldPhase.HAND_TRANSLUCENT, List.of(AvelGraphGeometry.HAND_TRANSLUCENT));
        return phases;
    }
}

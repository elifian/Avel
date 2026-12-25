package dev.elifian.avel.common.runtime.draw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.runtime.coreshader.AvelCoreProgram;
import dev.elifian.avel.common.runtime.draw.AvelVanillaShader.DrawPass;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The graph picks a batch's program through its geometry class and draw kind; for every vanilla shader, phase and pass
 * it must land on the program the old per-shader choice picked (requested kind down its fallback chain), for packs with every program and
 * packs that leave most kinds to the fallback chain.
 */
final class AvelDrawClassTest {
    private static final List<String> CORE_SHADERS = List.of("position", "position_color", "position_color_lightmap", "position_color_tex_lightmap", "position_tex", "position_tex_color", "position_tex_color_normal", "position_tex_lightmap_color", "particle", "rendertype_solid", "rendertype_cutout_mipped", "rendertype_cutout", "rendertype_translucent", "rendertype_translucent_moving_block", "rendertype_translucent_no_crumbling", "rendertype_armor_cutout_no_cull", "rendertype_entity_solid", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull", "rendertype_entity_cutout_no_cull_z_offset", "rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull", "rendertype_entity_translucent", "rendertype_entity_translucent_emissive", "rendertype_entity_smooth_cutout", "rendertype_beacon_beam", "rendertype_entity_decal", "rendertype_entity_no_outline", "rendertype_entity_shadow", "rendertype_entity_alpha", "rendertype_eyes", "rendertype_energy_swirl", "rendertype_leash", "rendertype_water_mask", "rendertype_outline", "rendertype_armor_glint", "rendertype_armor_entity_glint", "rendertype_glint_translucent", "rendertype_glint", "rendertype_entity_glint", "rendertype_entity_glint_direct", "rendertype_text", "rendertype_text_background", "rendertype_text_intensity", "rendertype_text_see_through", "rendertype_text_background_see_through", "rendertype_text_intensity_see_through", "rendertype_lightning", "rendertype_tripwire", "rendertype_end_portal", "rendertype_end_gateway", "rendertype_clouds", "rendertype_lines", "rendertype_crumbling", "rendertype_breeze_wind");
    private static final Set<AvelProgramKind> FEW_PROGRAMS = EnumSet.of(AvelProgramKind.SHADOW, AvelProgramKind.GBUFFERS_BASIC, AvelProgramKind.GBUFFERS_TEXTURED, AvelProgramKind.GBUFFERS_TERRAIN, AvelProgramKind.GBUFFERS_ENTITIES, AvelProgramKind.GBUFFERS_WATER);
    private static final Set<AvelProgramKind> SOME_PROGRAMS = EnumSet.of(AvelProgramKind.SHADOW, AvelProgramKind.SHADOW_ENTITIES, AvelProgramKind.GBUFFERS_BASIC, AvelProgramKind.GBUFFERS_TEXTURED, AvelProgramKind.GBUFFERS_TEXTURED_LIT, AvelProgramKind.GBUFFERS_SKYBASIC, AvelProgramKind.GBUFFERS_TERRAIN, AvelProgramKind.GBUFFERS_BLOCK, AvelProgramKind.GBUFFERS_ENTITIES, AvelProgramKind.GBUFFERS_PARTICLES, AvelProgramKind.GBUFFERS_HAND, AvelProgramKind.GBUFFERS_WATER, AvelProgramKind.GBUFFERS_SPIDEREYES, AvelProgramKind.GBUFFERS_BEACONBEAM);

    private static final List<String> ENTITY_ATTRIBUTES = List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal");
    private static final Set<AvelWorldPhase> SHADOW_PHASES = EnumSet.of(AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.TERRAIN_TRANSLUCENT);
    private static final Map<AvelWorldPhase, List<AvelGraphGeometry>> CLASSES_OF_PHASE = Map.ofEntries(
            Map.entry(AvelWorldPhase.SKY, List.of(AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL)),
            Map.entry(AvelWorldPhase.TERRAIN_OPAQUE, List.of(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT)),
            Map.entry(AvelWorldPhase.ENTITIES, List.of(AvelGraphGeometry.ENTITIES, AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC, AvelGraphGeometry.LIGHTNING)),
            Map.entry(AvelWorldPhase.BLOCK_ENTITIES, List.of(AvelGraphGeometry.BLOCK_ENTITIES, AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC)),
            Map.entry(AvelWorldPhase.DESTROY_OVERLAY, List.of(AvelGraphGeometry.DESTROY_OVERLAY)),
            Map.entry(AvelWorldPhase.PARTICLES, List.of(AvelGraphGeometry.OPAQUE_PARTICLES, AvelGraphGeometry.EARLY_PARTICLES, AvelGraphGeometry.PARTICLES)),
            Map.entry(AvelWorldPhase.HAND, List.of(AvelGraphGeometry.HAND_SOLID)),
            Map.entry(AvelWorldPhase.ENTITIES_TRANSLUCENT, List.of(AvelGraphGeometry.TRANSLUCENT_ENTITIES, AvelGraphGeometry.LIGHTNING)),
            Map.entry(AvelWorldPhase.TERRAIN_TRANSLUCENT, List.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT)),
            Map.entry(AvelWorldPhase.TRIPWIRE, List.of(AvelGraphGeometry.TRIPWIRE)),
            Map.entry(AvelWorldPhase.CLOUDS, List.of(AvelGraphGeometry.CLOUDS)),
            Map.entry(AvelWorldPhase.WEATHER, List.of(AvelGraphGeometry.WEATHER)),
            Map.entry(AvelWorldPhase.WORLD_BORDER, List.of(AvelGraphGeometry.WORLD_BORDER)),
            Map.entry(AvelWorldPhase.HAND_TRANSLUCENT, List.of(AvelGraphGeometry.HAND_TRANSLUCENT)));

    @Test
    void packWithEveryProgram() {
        assertSameChoice(EnumSet.allOf(AvelProgramKind.class));
    }

    @Test
    void packWithSomePrograms() {
        assertSameChoice(SOME_PROGRAMS);
    }

    @Test
    void packWithFewPrograms() {
        assertSameChoice(FEW_PROGRAMS);
    }

    /** Leashes get a class of their own for native packs and keep the basic draw kind the Iris line draw routes by. */
    @Test
    void leashDrawsAsBasicInsideTheLineDraw() {
        AvelProgramKind requested = AvelDrawClass.requestedKind("rendertype_leash", null, List.of(), true, AvelWorldPhase.ENTITIES, DrawPass.GBUFFERS);
        assertEquals(AvelGraphGeometry.BASIC, AvelDrawClass.geometry(requested, AvelWorldPhase.ENTITIES, false, false));
        assertEquals(AvelGraphDrawKind.BASIC, AvelDrawClass.drawKind(requested, AvelGraphGeometry.BASIC, false));
    }

    /** The outline of a block is a line batch of its own; leashes and debug shapes are the basic class, in both entity phases. */
    @Test
    void lineBatchesAndBasicBatchesAreClassesOfTheirOwn() {
        AvelProgramKind lines = AvelDrawClass.requestedKind("rendertype_lines", null, List.of(), true, AvelWorldPhase.ENTITIES, DrawPass.GBUFFERS);
        assertEquals(AvelGraphGeometry.LINES, AvelDrawClass.geometry(lines, AvelWorldPhase.ENTITIES, false, false));
        assertEquals(null, AvelDrawClass.drawKind(lines, AvelGraphGeometry.LINES, false));
        for (AvelWorldPhase phase : List.of(AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES)) {
            AvelProgramKind basic = AvelDrawClass.requestedKind("position_color", null, List.of(), true, phase, DrawPass.GBUFFERS);
            assertEquals(AvelGraphGeometry.BASIC, AvelDrawClass.geometry(basic, phase, false, false), phase::toString);
        }
    }

    /**
     * ChaosLib's instanced Geo shader declares bone and instance buffers next to an entity format; a class program in its
     * place would draw every instance at the origin in the rest pose, so it keeps its program in the colour and shadow pass.
     */
    @Test
    void modShaderWithItsOwnBuffersKeepsItsProgram() {
        List<String> declared = List.of("Sampler0", "Sampler1", "Sampler2", "ProjMat", "IViewRotMat", "TextureMat", "ColorModulator", "Light0_Direction", "Light1_Direction", "FogStart", "FogEnd", "FogColor", "FogShape", "BoneCount", "ChaosInstanceBase", "InstanceMatrixSampler", "BonePoseSampler");
        boolean readsOnlyHostInputs = AvelDrawClass.readsOnlyHostInputs(AvelCoreProgram.Host.LEGACY_120, declared);

        assertFalse(readsOnlyHostInputs);
        assertNull(AvelDrawClass.requestedKind("chaoslib:geo_dynamic_instanced", null, ENTITY_ATTRIBUTES, readsOnlyHostInputs, AvelWorldPhase.ENTITIES, DrawPass.GBUFFERS));
        assertNull(AvelDrawClass.requestedKind("chaoslib:geo_dynamic_instanced", null, ENTITY_ATTRIBUTES, readsOnlyHostInputs, AvelWorldPhase.ENTITIES, DrawPass.SHADOW));
    }

    /** A mod shader declaring what vanilla's entity shader does draws as a mod model, lit and shadowed like an entity. */
    @Test
    void modShaderWithVanillaInputsDrawsAsModModel() {
        List<String> legacy = List.of("Sampler0", "Sampler1", "Sampler2", "ModelViewMat", "ProjMat", "IViewRotMat", "ColorModulator", "Light0_Direction", "Light1_Direction", "FogStart", "FogEnd", "FogColor", "FogShape");
        boolean readsOnlyHostInputs = AvelDrawClass.readsOnlyHostInputs(AvelCoreProgram.Host.LEGACY_120, legacy);

        assertTrue(readsOnlyHostInputs);
        assertEquals(AvelVanillaShaderMap.modModelKind(AvelWorldPhase.ENTITIES), AvelDrawClass.requestedKind("examplemod:creature", null, ENTITY_ATTRIBUTES, readsOnlyHostInputs, AvelWorldPhase.ENTITIES, DrawPass.GBUFFERS));
        assertEquals(AvelProgramKind.GBUFFERS_ENTITIES, AvelDrawClass.requestedKind("examplemod:creature", null, ENTITY_ATTRIBUTES, readsOnlyHostInputs, AvelWorldPhase.ENTITIES, DrawPass.SHADOW));
    }

    /** On the pipeline host the game binds uniform blocks, not single uniforms; a block of the mod's own is its own input. */
    @Test
    void pipelineHostComparesUniformBlocks() {
        List<String> vanilla = List.of("Sampler0", "Sampler2", "Projection", "DynamicTransforms", "Fog", "Globals", "Lighting");
        List<String> boned = List.of("Sampler0", "Sampler2", "Projection", "DynamicTransforms", "BonePoses");

        assertTrue(AvelDrawClass.readsOnlyHostInputs(AvelCoreProgram.Host.PIPELINE, vanilla));
        assertFalse(AvelDrawClass.readsOnlyHostInputs(AvelCoreProgram.Host.PIPELINE, boned));
    }

    private static void assertSameChoice(Set<AvelProgramKind> programs) {
        StringBuilder gaps = new StringBuilder();
        for (String shader : CORE_SHADERS) {
            for (AvelWorldPhase phase : EnumSet.range(AvelWorldPhase.SKY, AvelWorldPhase.HAND_TRANSLUCENT)) {
                if (phase == AvelWorldPhase.DEFERRED) continue;
                boolean hasDeferredRun = phase.ordinal() > AvelWorldPhase.DEFERRED.ordinal();
                compare(programs, shader, phase, DrawPass.GBUFFERS, hasDeferredRun, gaps);
                if (hasDeferredRun) compare(programs, shader, phase, DrawPass.GBUFFERS_AFTER_DEFERRED, true, gaps);
                if (SHADOW_PHASES.contains(phase)) compare(programs, shader, phase, DrawPass.SHADOW, false, gaps);
            }
        }
        assertTrue(gaps.isEmpty(), "shader phase pass deferred: old program -> graph program\n" + gaps);
    }

    private static void compare(Set<AvelProgramKind> programs, String shader, AvelWorldPhase phase, DrawPass drawPass, boolean hasDeferredRun, StringBuilder gaps) {
        AvelProgramKind requested = AvelDrawClass.requestedKind(shader, null, List.of(), true, phase, drawPass);
        boolean isShadowPass = drawPass == DrawPass.SHADOW;
        if (requested == null || !isShadowPass && !occursIn(phase, requested)) return;
        AvelGraphGeometry geometry = AvelDrawClass.geometry(requested, phase, isShadowPass, hasDeferredRun);
        AvelProgramKind old = resolve(programs, isShadowPass ? AvelVanillaShaderMap.shadowKind(requested) : AvelIrisGraphImporter.programKind(geometry, requested));
        AvelProgramKind graph = geometry == null ? null : graphChoice(programs, requested, geometry, isShadowPass);
        if (old != graph) gaps.append(shader).append(' ').append(phase).append(' ').append(drawPass).append(' ').append(hasDeferredRun).append(": ").append(old).append(" -> ").append(graph).append(" (").append(geometry).append(")\n");
    }

    /** What the importer's scene draw of the class holds for the batch: the sub-draw of its kind if it differs, else the class's own. */
    private static AvelProgramKind graphChoice(Set<AvelProgramKind> programs, AvelProgramKind requested, AvelGraphGeometry geometry, boolean isShadowPass) {
        if (isShadowPass) return resolve(programs, AvelIrisGraphImporter.shadowKind(geometry));
        AvelProgramKind source = resolve(programs, AvelIrisGraphImporter.sceneKind(geometry));
        AvelGraphDrawKind drawKind = AvelDrawClass.drawKind(requested, geometry, false);
        if (drawKind == null || !AvelIrisGraphImporter.subKinds(geometry).contains(requested)) return source;
        AvelProgramKind sub = resolve(programs, AvelIrisGraphImporter.programKind(geometry, requested));
        return sub != source ? sub : source;
    }

    /**
     * Shader names map to kinds without regard to the phase, so most pairs of the sweep never occur in play. The kinds that
     * do occur in a phase are those the importer gives its classes, checked against play by AvelImporterKindsTest.
     */
    private static boolean occursIn(AvelWorldPhase phase, AvelProgramKind requested) {
        for (AvelGraphGeometry geometry : CLASSES_OF_PHASE.getOrDefault(phase, List.of())) {
            if (AvelIrisGraphImporter.sceneKind(geometry) == requested || AvelIrisGraphImporter.subKinds(geometry).contains(requested)) return true;
        }
        return false;
    }

    private static AvelProgramKind resolve(Set<AvelProgramKind> programs, AvelProgramKind kind) {
        for (AvelProgramKind candidate = kind; candidate != null; candidate = candidate.fallback()) {
            if (programs.contains(candidate)) return candidate;
        }
        return null;
    }
}

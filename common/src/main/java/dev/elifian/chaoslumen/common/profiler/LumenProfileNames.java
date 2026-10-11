package dev.elifian.chaoslumen.common.profiler;

import static java.util.Map.entry;

import java.util.List;
import java.util.Locale;
import java.util.Map;

final class LumenProfileNames {
    private static final String TRANSLATION_KEY_PREFIX = "chaoslumen.profiler.scope.";
    private static final String HELP_KEY_PREFIX = "chaoslumen.profiler.help.";
    private static final String SCOPE_ID_SEPARATOR = ":";
    private static final String GROUP_ID_SUFFIX = "*";
    private static final String PHASE_ID_PREFIX = "gbuffers ";
    private static final String UNKNOWN_FAMILY = "other";
    private static final List<String> PASS_FAMILIES =
            List.of("shadowcomp", "prepare", "deferred", "composite", "begin", "setup", "final");
    private static final Map<String, String> ENGLISH_NAMES = Map.ofEntries(
            entry("frame", "World frame, total"),
            entry("shadow", "Shadow map"),
            entry("shadow.terrain", "Shadow: terrain"),
            entry("shadow.entities", "Shadow: entities"),
            entry("shadow.block_entities", "Shadow: block entities"),
            entry("shadow.translucent", "Shadow: translucent terrain"),
            entry("shadow.geometry", "Shadow: mod geometry"),
            entry("shadow.copies", "Shadow: depth copies and mipmaps"),
            entry("phase.frame_begin", "Frame start"),
            entry("phase.sky", "Sky"),
            entry("phase.terrain_opaque", "Terrain (opaque)"),
            entry("phase.entities", "Entities"),
            entry("phase.block_entities", "Block entities"),
            entry("phase.destroy_overlay", "Block breaking cracks"),
            entry("phase.hand", "Hand"),
            entry("phase.deferred", "Deferred stage"),
            entry("phase.terrain_translucent", "Terrain (translucent)"),
            entry("phase.tripwire", "Tripwire"),
            entry("phase.particles", "Particles"),
            entry("phase.clouds", "Clouds"),
            entry("phase.weather", "Rain and snow"),
            entry("phase.world_border", "World border"),
            entry("phase.hand_translucent", "Hand (translucent)"),
            entry("phase.composite", "Composite stage"),
            entry("phase.final", "Final stage"),
            entry("phase.frame_end", "Frame end"),
            entry("group.setup", "Setup passes"),
            entry("group.begin", "Frame begin passes"),
            entry("group.prepare", "Pre-lighting preparation"),
            entry("group.deferred", "Deferred lighting"),
            entry("group.composite", "Post-processing chain"),
            entry("group.shadowcomp", "Shadow map post-processing"),
            entry("group.final", "Final output"),
            entry("group.other", "Pass group: %s"),
            entry("pass.setup", "Setup: %s"),
            entry("pass.begin", "Frame begin: %s"),
            entry("pass.prepare", "Preparation: %s"),
            entry("pass.deferred", "Deferred lighting: %s"),
            entry("pass.composite", "Post-processing: %s"),
            entry("pass.shadowcomp", "Shadow post-processing: %s"),
            entry("pass.final", "Final output: %s"),
            entry("pass.other", "Pass: %s"),
            entry("compute", "Compute: %s"),
            entry("external", "External render: %s"),
            entry("uniform_provider", "Uniforms: %s"),
            entry("cpu.frame_scheduler", "Frame scheduler (own CPU work)"),
            entry("cpu.frame_uniforms", "Frame uniforms total"),
            entry("cpu.custom_uniforms", "Custom uniform expressions"),
            entry("cpu.uniform_providers", "Mod uniforms total"),
            entry("cpu.uniform_upload", "Uniform upload"),
            entry("cpu.vanilla_shader_binding", "Vanilla shader replacement"),
            entry("cpu.terrain_program_binding", "Terrain program binding (Sodium)"),
            entry("cpu.terrain_setup", "Vanilla terrain setup (Sodium)"));
    private static final Map<String, String> ENGLISH_HELP = Map.ofEntries(
            entry("frame", "Everything ChaosLumen and the shader pack draw for the world in one frame, from frame"
                    + " start to the final stage. GUI and buffer swap are outside."),
            entry("shadow", "Renders the scene from the sun or moon into the shadow map with the pack's shadow"
                    + " programs. Cost grows with shadow resolution and shadow distance."),
            entry("phase", "A vanilla world-render phase drawn with the pack's gbuffers programs: the geometry"
                    + " draws plus ChaosLumen's program and uniform setup for them."),
            entry("family.setup", "Pack setup programs: run after the pack loads or the window resizes, not"
                    + " every frame."),
            entry("family.begin", "Pack begin programs: run at the start of every frame, before any geometry."),
            entry("family.prepare", "Pack prepare programs: fullscreen passes before terrain, usually sky or"
                    + " ambient occlusion preparation."),
            entry("family.deferred", "Pack deferred programs: fullscreen lighting passes after opaque geometry"
                    + " and before translucent geometry."),
            entry("family.composite", "Pack composite programs: fullscreen post-processing after all geometry,"
                    + " such as fog, reflections, bloom, depth of field and tonemapping."),
            entry("family.shadowcomp", "Pack shadowcomp programs: passes over the shadow map after it is"
                    + " rendered."),
            entry("family.final", "Pack final program: writes the finished image to the screen, followed by"
                    + " mod passes inserted at the end."),
            entry("family.other", "A shader pack pass whose name does not match a standard stage."),
            entry("compute", "A compute shader dispatch from the shader pack, run before the pass it belongs"
                    + " to."),
            entry("external", "Rendering outside the shader pack: passes and sky renderers registered through the"
                    + " ChaosLumen API, other mods' render code and vanilla or loader render stages."),
            entry("uniform_provider", "A mod uniform provider updating its values for this frame."),
            entry("cpu.frame_scheduler", "ChaosLumen render-thread time inside world-render hooks: binding"
                    + " targets, copying depth, capturing and restoring GL state. Passes, shadows and uniforms run"
                    + " inside it are listed in their own rows and not counted here."),
            entry("cpu.frame_uniforms", "Computing and uploading per-frame uniforms such as camera, time,"
                    + " weather and matrices."),
            entry("cpu.custom_uniforms", "Evaluating the pack's custom uniforms and variables from"
                    + " shaders.properties."),
            entry("cpu.uniform_providers", "All mod uniform providers together."),
            entry("cpu.uniform_upload", "Copying changed uniform values into GPU uniform buffers."),
            entry("cpu.vanilla_shader_binding", "Replacing vanilla shaders for entities, particles and other"
                    + " world draws with pack gbuffers programs."),
            entry("cpu.terrain_program_binding", "Binding the pack terrain program and its uniforms for Sodium"
                    + " chunk draws."),
            entry("cpu.terrain_setup", "Sodium's own terrain setup, such as visibility and chunk upload"
                    + " scheduling, while the pack is active."));

    private LumenProfileNames() {
    }

    static LumenProfileLabel label(LumenProfileKind kind, String name) {
        String scopeId = kind.name().toLowerCase(Locale.ROOT) + SCOPE_ID_SEPARATOR + name;
        return switch (kind) {
            case FRAME -> label("frame", null, null, scopeId, "frame");
            case SHADOW -> name.equals("shadow") ? label("shadow", null, name, scopeId, "shadow")
                    : label("shadow." + name, null, null, scopeId, "shadow");
            case GROUP -> groupLabel(name, scopeId);
            case PHASE -> label("phase." + name, null, PHASE_ID_PREFIX + name, scopeId, "phase");
            case PASS -> label("pass." + passFamily(name), name, null, scopeId, "family." + passFamily(name));
            case COMPUTE -> label("compute", name, null, scopeId, "compute");
            case EXTERNAL -> label("external", name, null, scopeId, "external");
            case UNIFORM_PROVIDER -> label("uniform_provider", name, null, scopeId, "uniform_provider");
            case CPU -> label("cpu." + name, null, null, scopeId, "cpu." + name);
        };
    }

    private static LumenProfileLabel groupLabel(String programName, String scopeId) {
        String family = passFamily(programName);
        String groupId = programName + GROUP_ID_SUFFIX;
        return family.equals(UNKNOWN_FAMILY) ? label("group." + family, groupId, null, scopeId, "family." + family)
                : label("group." + family, null, groupId, scopeId, "family." + family);
    }

    private static String passFamily(String programName) {
        for (String family : PASS_FAMILIES) {
            if (programName.startsWith(family)) {
                return family;
            }
        }
        return UNKNOWN_FAMILY;
    }

    private static LumenProfileLabel label(String key, String argument, String technicalId, String scopeId,
            String helpKey) {
        String englishTemplate = ENGLISH_NAMES.getOrDefault(key, key);
        return new LumenProfileLabel(TRANSLATION_KEY_PREFIX + key, englishTemplate, argument, technicalId, scopeId,
                HELP_KEY_PREFIX + helpKey, ENGLISH_HELP.getOrDefault(helpKey, ""));
    }
}

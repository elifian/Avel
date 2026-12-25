package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.transform.AvelSurfaceDefines;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelFragmentOutputs;
import dev.elifian.avel.common.pack.graph.AvelNativeSurface;
import dev.elifian.avel.common.shader.check.AvelShaderTypes;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.reflect.AvelShaderBuiltins;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

/**
 * The mod hooks of a native draw, run around the pack's entries as the GLSL path runs them around a pack's main. Hooks are
 * GLSL over the state of vertex_state.glsl, so the layout decodes through its GLSL prelude, whose init also does what the
 * scene module does for draws without hooks, except the entity colour. The fragment text tests the outputs it writes through
 * the {@code avel_out_<location>} and {@code avel_target_<target>} macros the emitter defines in front of it.
 */
final class AvelNativeHooks {
    private static final String PRELUDE = "@avel/layout/prelude.avsl";
    private static final String PRELUDE_DISTANT_HORIZONS = "@avel/layout/prelude_distant_horizons.avsl";
    private static final String SCENE_ENTITY_COLOR = "@avel/layout/scene_entity_color.avsl";
    private static final String VERTEX_INIT = "avel_hooked_vertex_init";
    private static final String VERTEX_FINISH = "avel_hooked_vertex_finish";
    private static final String FRAGMENT_INIT = "avel_hooked_fragment_init";
    private static final String FRAGMENT_FINISH = "avel_hooked_fragment_finish";
    private static final String DISTANT_HORIZONS_MATERIAL = "int avel_vertex_dh_material() {\n    return dhMaterialId;\n}\n";
    private static final String SURFACE_TEXTURE = "avel_surfaceTexture";
    private static final String SURFACE_TEXTURE_TYPE = "sampler2D";
    private static final String TARGET_MACRO_PREFIX = "avel_target_";
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_]\\w*");
    private static final Pattern NAMED_OUTPUT = Pattern.compile("\\b(?:avel_out_\\d+|avel_gcolor)\\b");

    private AvelNativeHooks() {
    }

    /**
     * The format of a draw in {@code view} with {@code injections} run around the pack's entries.
     *
     * @param customBlock the block that holds the uniforms of mods, null when none is registered
     * @param modules the pack's checked modules, which declare the targets of {@code surface}
     * @param isVertexAndFragment whether the program is exactly a vertex and a fragment entry, the only kind with a
     *        fragment text, since a stage between them would have to pass the varyings on
     * @param addonFragment the fragment code of the layout to shade the colour with, empty for none
     * @param hostCodes the parsed host code of texts other variants of the pack made already
     */
    static AvelShaderVertexFormat format(AvelVertexLayout layout, List<String> attributes, AvelNativeProgram.View view, List<AvelShaderInjection> injections, @Nullable AvelHostBlock customBlock, AvelNativeSurface surface, List<AvelShaderModule> modules, boolean isVertexAndFragment, String addonFragment, HostCodes hostCodes) {
        boolean usesSurface = usesSurface(injections);
        VertexSource vertexSource = new VertexSource(layout, vertexText(layout, view, injections, usesSurface), customBlock);
        AvelShaderHostCode vertex = hostCodes.vertex.computeIfAbsent(vertexSource, AvelNativeHooks::vertexHostCode);
        AvelShaderVertexFormat.Scene scene = layout.isSodiumTerrain() ? AvelShaderVertexFormat.Scene.NONE : new AvelShaderVertexFormat.Scene(AvelVertexDecodes.modules(SCENE_ENTITY_COLOR), Map.of("avel_sceneEntityColor", AvelVertexDecodes.sceneEntityColor()));
        AvelShaderHostCode fragment = isVertexAndFragment ? fragmentHostCode(layout, injections, customBlock, surface, modules, usesSurface, addonFragment, hostCodes) : AvelShaderHostCode.NONE;
        return new AvelShaderVertexFormat(AvelVertexDecodes.modules(decode(layout)), attributes, vertex, scene, fragment, AvelVertexDecodes.fragmentGuard(layout, view));
    }

    /** The samplers the hook texts and {@code addonFragment} declare, GLSL name to GLSL type. */
    static Map<String, String> samplers(List<AvelShaderInjection> injections, String addonFragment) {
        Map<String, String> samplers = new LinkedHashMap<>();
        for (AvelShaderInjection injection : injections) collectSamplers(injection.declarationSource(), samplers);
        collectSamplers(addonFragment, samplers);
        if (usesSurface(injections)) samplers.put(SURFACE_TEXTURE, SURFACE_TEXTURE_TYPE);
        return samplers;
    }

    private static String decode(AvelVertexLayout layout) {
        return AvelVertexDecodes.isDistantHorizons(layout) ? PRELUDE_DISTANT_HORIZONS : PRELUDE;
    }

    private static String vertexText(AvelVertexLayout layout, AvelNativeProgram.View view, List<AvelShaderInjection> injections, boolean usesSurface) {
        StringBuilder text = new StringBuilder(layout.prelude()).append('\n');
        if (AvelVertexDecodes.isDistantHorizons(layout)) text.append(DISTANT_HORIZONS_MATERIAL);
        for (AvelShaderInjection injection : injections) appendVaryings(text, injection, "out ");
        text.append(AvelVertexDecodes.dynamicLightFunctions());
        for (AvelShaderInjection injection : injections) {
            if (isDeclaredIn(injection, true)) text.append(injection.declarationSource()).append('\n');
        }
        if (usesSurface) text.append(AvelShaderResources.load("transform/surface_vertex_declarations.glsl"));
        text.append("void ").append(VERTEX_INIT).append("() {\n").append(AvelShaderResources.load("transform/vertex_main_initialise.glsl")).append(AvelVertexDecodes.colorSteps(layout, view));
        if (view != AvelNativeProgram.View.SHADOW) text.append(AvelVertexDecodes.lightmapSteps());
        appendHooks(text, injections, AvelShaderHook.VERTEX_BEFORE);
        text.append("}\nvoid ").append(VERTEX_FINISH).append("() {\n");
        if (usesSurface) text.append(AvelShaderResources.load("transform/surface_vertex.glsl"));
        appendHooks(text, injections, AvelShaderHook.VERTEX_AFTER);
        return text.append("}\n").toString();
    }

    /**
     * Text with an init only when something runs before the entry; NONE when the fragment stage has nothing to run. The
     * albedo LOD bias of Sodium comes from the {@code flat out} global of sodium_shared.glsl, which the vertex text has
     * anyway, so the linker biases lookups with it instead of forwarding a second interpolant.
     */
    private static AvelShaderHostCode fragmentHostCode(AvelVertexLayout layout, List<AvelShaderInjection> injections, @Nullable AvelHostBlock customBlock, AvelNativeSurface surface, List<AvelShaderModule> modules, boolean usesSurface, String addonFragment, HostCodes hostCodes) {
        boolean replacesAlbedo = injections.stream().anyMatch(AvelShaderInjection::replacesAlbedo);
        boolean runsBefore = replacesAlbedo || injections.stream().anyMatch(injection -> injection.hasHook(AvelShaderHook.FRAGMENT_BEFORE));
        boolean receivesLodBias = layout.isSodiumTerrain();
        StringBuilder globals = new StringBuilder();
        for (AvelShaderInjection injection : injections) {
            appendVaryings(globals, injection, "in ");
            if (isDeclaredIn(injection, false)) globals.append(injection.declarationSource()).append('\n');
        }
        boolean runsAfter = usesSurface || !addonFragment.isEmpty() || injections.stream().anyMatch(injection -> injection.hasHook(AvelShaderHook.FRAGMENT_AFTER));
        if (globals.isEmpty() && !runsBefore && !runsAfter && !receivesLodBias) return AvelShaderHostCode.NONE;
        StringBuilder text = new StringBuilder();
        if (surface.layout().isLinear()) text.append("#define AVEL_GCOLOR_LINEAR\n");
        SymbolId colour = surface.targetOf(0);
        if (colour != null) {
            String macro = AvelShaderBuiltins.targetMacro(colour);
            text.append("#ifdef ").append(macro).append("\n#define avel_gcolor ").append(macro).append("\n#endif\n");
        }
        if (receivesLodBias) text.append("flat in float avel_albedoLodBias;\n#define AVEL_ALBEDO_LOD_BIAS avel_albedoLodBias\n");
        if (usesSurface) {
            text.append(AvelShaderResources.load("transform/surface_fragment_declarations.glsl"));
            appendSurfaceDefines(text, surface, modules);
        }
        text.append(globals).append(addonFragment).append('\n');
        if (replacesAlbedo) text.append("vec4 avel_albedo;\n");
        if (runsBefore) {
            text.append("void ").append(FRAGMENT_INIT).append("() {\n");
            if (replacesAlbedo) text.append(AvelShaderResources.load("transform/fragment_main_reset_albedo.glsl"));
            appendHooks(text, injections, AvelShaderHook.FRAGMENT_BEFORE);
            text.append("}\n");
        }
        text.append("void ").append(FRAGMENT_FINISH).append("() {\n");
        if (!addonFragment.isEmpty()) text.append("#ifdef avel_gcolor\n    avel_gcolor.rgb = avel_foreignShade(avel_gcolor.rgb);\n#endif\n");
        if (usesSurface) {
            text.append(AvelShaderResources.load("transform/surface_read.glsl"));
            appendHooks(text, injections, AvelShaderHook.SURFACE);
            text.append(AvelShaderResources.load("transform/surface_write.glsl"));
        }
        appendHooks(text, injections, AvelShaderHook.FRAGMENT_AFTER);
        Set<String> values = new HashSet<>();
        if (replacesAlbedo) values.add(AvelShaderHostCode.ALBEDO);
        if (receivesLodBias) values.add(AvelShaderHostCode.ALBEDO_LOD_BIAS);
        FragmentSource source = new FragmentSource(layout.glslVersion(), text.append("}\n").toString(), customBlock, runsBefore, values);
        return hostCodes.fragment.computeIfAbsent(source, AvelNativeHooks::fragmentHostCode);
    }

    private static AvelShaderHostCode vertexHostCode(VertexSource source) {
        return AvelVertexDecodes.hostCode(source.layout(), readingCustomBlock(source.glsl(), source.customBlock()), VERTEX_INIT, VERTEX_FINISH);
    }

    private static AvelShaderHostCode fragmentHostCode(FragmentSource source) {
        String glsl = readingCustomBlock(source.glsl(), source.customBlock());
        return new AvelShaderHostCode(glsl, null, source.glslVersion(), source.runsBefore() ? FRAGMENT_INIT : null, FRAGMENT_FINISH, source.values(), List.of(), AvelVertexDecodes.declarations(glsl), List.of());
    }

    /** A define naming a target the stage does not write stays undefined, so the surface read and write skip that field. */
    private static void appendSurfaceDefines(StringBuilder text, AvelNativeSurface surface, List<AvelShaderModule> modules) {
        Map<String, String> defines = AvelSurfaceDefines.of(surface.layout(), colorTarget -> output(surface.targetOf(colorTarget), modules), warning -> Avel.LOGGER.debug("Mod hooks: {}", warning));
        defines.forEach((name, value) -> {
            String define = "#define " + name + " " + value + "\n";
            if (!value.startsWith(TARGET_MACRO_PREFIX)) {
                text.append(define);
                return;
            }
            int components = value.indexOf('.');
            text.append("#ifdef ").append(components < 0 ? value : value.substring(0, components)).append('\n').append(define).append("#endif\n");
        });
    }

    /** Fragment entries write a target as four components of its format's scalar, as the checker types them. */
    private static AvelFragmentOutputs.@Nullable Output output(@Nullable SymbolId target, List<AvelShaderModule> modules) {
        if (target == null) return null;
        for (AvelShaderModule module : modules) {
            for (Resource resource : module.resources()) {
                if (resource.id().equals(target)) return new AvelFragmentOutputs.Output(AvelShaderBuiltins.targetMacro(target), Numeric.vector(AvelShaderTypes.formatScalar(resource.format()), 4).toString());
            }
        }
        return null;
    }

    private static void appendVaryings(StringBuilder text, AvelShaderInjection injection, String direction) {
        injection.varyings().forEach((name, type) -> text.append(type.isInteger() ? "flat " : "").append(direction).append(type.glslName()).append(' ').append(name).append(";\n"));
    }

    /** Each hook in its own scope; a FRAGMENT_AFTER hook runs only when the stage has every output it names. */
    private static void appendHooks(StringBuilder text, List<AvelShaderInjection> injections, AvelShaderHook hook) {
        for (AvelShaderInjection injection : injections) {
            if (!injection.hasHook(hook)) continue;
            String source = injection.hookSource(hook);
            Set<String> named = new TreeSet<>();
            if (hook == AvelShaderHook.FRAGMENT_AFTER) {
                Matcher output = NAMED_OUTPUT.matcher(source);
                while (output.find()) named.add(output.group());
            }
            if (!named.isEmpty()) text.append("#if defined(").append(String.join(") && defined(", named)).append(")\n");
            text.append("    {\n").append(source).append("\n    }\n");
            if (!named.isEmpty()) text.append("#endif\n");
        }
    }

    /** As the GLSL path declares them: in the stages with hooks of the injection, or in both when it has none. */
    private static boolean isDeclaredIn(AvelShaderInjection injection, boolean isVertexStage) {
        boolean hasVertexHooks = hasHookIn(injection, true);
        boolean hasFragmentHooks = hasHookIn(injection, false);
        return isVertexStage ? hasVertexHooks || !hasFragmentHooks : hasFragmentHooks || !hasVertexHooks;
    }

    private static boolean hasHookIn(AvelShaderInjection injection, boolean isVertexStage) {
        for (AvelShaderHook hook : AvelShaderHook.values()) {
            if (hook.isVertexStage() == isVertexStage && injection.hasHook(hook)) return true;
        }
        return false;
    }

    private static boolean usesSurface(List<AvelShaderInjection> injections) {
        return injections.stream().anyMatch(injection -> injection.hasHook(AvelShaderHook.SURFACE));
    }

    private static void collectSamplers(String declarations, Map<String, String> samplers) {
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(AvelGlslLexer.tokenize(declarations))) {
            boolean isOpaqueUniform = parsed.kind() == StatementKind.DECLARATION && parsed.hasQualifier("uniform") && AvelGlslTypes.isOpaque(parsed.type());
            if (!isOpaqueUniform) continue;
            for (Declarator declarator : parsed.declarators()) samplers.put(declarator.name(), parsed.type());
        }
    }

    /**
     * Parsed host code of hook texts by content. Every program of a pack runs the same hooks, so most variants repeat the
     * texts of others, also across option changes; the program registry of a runtime holds one. Variants prepare on
     * background threads.
     */
    static final class HostCodes {
        private final Map<VertexSource, AvelShaderHostCode> vertex = new ConcurrentHashMap<>();
        private final Map<FragmentSource, AvelShaderHostCode> fragment = new ConcurrentHashMap<>();
    }

    private record VertexSource(AvelVertexLayout layout, String glsl, @Nullable AvelHostBlock customBlock) {
    }

    private record FragmentSource(int glslVersion, String glsl, @Nullable AvelHostBlock customBlock, boolean runsBefore, Set<String> values) {
    }

    /** Hooks read the uniforms of mods by bare names, while the block of native programs has an instance name. */
    private static String readingCustomBlock(String glsl, @Nullable AvelHostBlock block) {
        if (block == null) return glsl;
        Set<String> words = new TreeSet<>();
        Matcher word = IDENTIFIER.matcher(glsl);
        while (word.find()) words.add(word.group());
        words.retainAll(block.members().values());
        StringBuilder text = new StringBuilder();
        for (String name : words) text.append("#define ").append(name).append(' ').append(block.instance()).append('.').append(name).append('\n');
        text.append(glsl);
        for (String name : words) text.append("#undef ").append(name).append('\n');
        return text.toString();
    }
}

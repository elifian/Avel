package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.transform.rewrite.AvelMainWrapper;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.check.AvelShaderTypes;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

/**
 * The AvelSL decode of each host vertex layout, kept as a module next to the layout's GLSL prelude and doing what that
 * prelude's init does. Layouts whose decode only GLSL can express, such as Flywheel instances and ChaosLib skinning, put
 * their own prelude in front as host code and read the vertex state it fills.
 */
final class AvelVertexDecodes {
    private static final String VANILLA_LAYOUT_PREFIX = "vanilla:";
    private static final String VANILLA = "@avel/layout/vanilla.avsl";
    //#if MC >= 26.3
    //$$ private static final String SODIUM_08 = "@avel/layout/sodium_0.9.avsl";
    //$$ private static final AvelShaderHostCode SODIUM_08_HOST = AvelShaderHostCode.everywhere(AvelShaderResources.load("layout/sodium_0.9_base_instance.glsl"));
    //#else
    private static final String SODIUM_08 = "@avel/layout/sodium_0.8.avsl";
    private static final AvelShaderHostCode SODIUM_08_HOST = AvelShaderHostCode.NONE;
    //#endif
    private static final String SODIUM_05 = "@avel/layout/sodium_0.5.avsl";
    /** Name of the vertex format AvelDhIntegration registers. */
    private static final String DISTANT_HORIZONS_LAYOUT = "distant_horizons";
    private static final String DISTANT_HORIZONS = "@avel/compat/distant_horizons/vertex.avsl";
    private static final String PRELUDE = "@avel/layout/prelude.avsl";
    private static final String HIDE_BEHIND_NEAR_TERRAIN = "@avel/layout/hide_behind_near_terrain.avsl";
    private static final String FADE_INTO_FAR_GEOMETRY = "@avel/layout/fade_into_far_geometry.avsl";
    private static final String HIDE_SKY_OBJECT = "@avel/layout/hide_sky_object.avsl";
    private static final String SCENE = "@avel/layout/scene.avsl";
    /** The init every layout prelude defines, filling the state of vertex_state.glsl. */
    private static final String PRELUDE_INIT = "avel_vertex_init";
    private static final String DYNAMIC_LIGHT_FUNCTIONS = "light/dynamic_lights.glsl";
    private static final String SCENE_COLOR = "avel_sceneColor";
    private static final String SCENE_UV2 = "avel_sceneUv2";
    private static final String SCENE_ENTITY_COLOR = "avel_sceneEntityColor";
    private static final String UV2_AS_DECODED = "vec2 avel_sceneUv2(vec2 avel_uv2, vec3 avel_position) {\n    return avel_uv2;\n}\n";
    private static final Pattern ATTRIBUTE = Pattern.compile("AVEL_ATTRIBUTE_LOCATION\\([^)]*\\)\\s+in\\s+(\\w+)\\s+(\\w+)\\s*;");
    private static final Pattern GLOBAL = Pattern.compile("^(?:layout\\s*\\(([^)]*)\\)\\s*)?(?:\\w+\\s+)*?(uniform|buffer)\\s+(\\w+)\\s*(\\w*)", Pattern.MULTILINE);
    private static final Pattern BINDING = Pattern.compile("binding\\s*=\\s*(\\d+)");
    private static final Map<String, List<AvelShaderModule>> MODULES = new ConcurrentHashMap<>();
    private static final Map<AvelVertexLayout, AvelShaderHostCode> PRELUDE_HOSTS = new ConcurrentHashMap<>();

    private AvelVertexDecodes() {
    }

    /** @param attributes the layout's attributes by location, blank where the draw binds nothing */
    static AvelShaderVertexFormat format(AvelVertexLayout layout, List<String> attributes) {
        if (layout.name().startsWith(VANILLA_LAYOUT_PREFIX)) return format(VANILLA, attributes, AvelShaderHostCode.NONE);
        if (layout == AvelVertexLayouts.sodium08()) return format(SODIUM_08, attributes, SODIUM_08_HOST);
        if (layout == AvelVertexLayouts.sodium05() || layout == AvelVertexLayouts.embeddium03()) return format(SODIUM_05, attributes, AvelShaderHostCode.NONE);
        if (isDistantHorizons(layout)) return format(DISTANT_HORIZONS, attributes, AvelShaderHostCode.NONE);
        return format(PRELUDE, attributes, PRELUDE_HOSTS.computeIfAbsent(layout, host -> hostCode(host, host.prelude(), PRELUDE_INIT, null)));
    }

    static boolean isDistantHorizons(AvelVertexLayout layout) {
        return AvelVertexLayouts.isAddon(layout) && layout.name().equals(DISTANT_HORIZONS_LAYOUT);
    }

    /** The format of a draw in {@code view}, with what the GLSL path's vertex main does to the vertex and its fragment guard. */
    static AvelShaderVertexFormat sceneFormat(AvelVertexLayout layout, List<String> attributes, AvelNativeProgram.View view) {
        Map<String, String> definitions = Map.of(SCENE_COLOR, sceneColor(layout, view), SCENE_UV2, view == AvelNativeProgram.View.SHADOW ? UV2_AS_DECODED : sceneUv2(), SCENE_ENTITY_COLOR, sceneEntityColor());
        AvelShaderVertexFormat format = format(layout, attributes).withScene(new AvelShaderVertexFormat.Scene(modules(SCENE), definitions));
        List<AvelShaderModule> guard = fragmentGuard(layout, view);
        return guard.isEmpty() ? format : format.withFragmentGuard(guard);
    }

    /**
     * Far geometry hides behind what vanilla drew and near terrain fades out into it; sky objects and weather are dropped
     * while the frame hides them.
     */
    static List<AvelShaderModule> fragmentGuard(AvelVertexLayout layout, AvelNativeProgram.View view) {
        return switch (view) {
            case SHADOW -> List.of();
            case SKY, WEATHER -> modules(HIDE_SKY_OBJECT);
            case FAR_GEOMETRY -> modules(HIDE_BEHIND_NEAR_TERRAIN);
            case SCENE -> {
                boolean isNearTerrain = layout.isSodiumTerrain() || AvelVertexLayouts.isVanillaBlock(layout);
                yield isNearTerrain && AvelVertexLayouts.hasAddons() ? modules(FADE_INTO_FAR_GEOMETRY) : List.of();
            }
        };
    }

    /** GLSL statements changing {@code avel_color} of the vertex with normal {@code avel_normal}, in the order of the GLSL path. */
    static String colorSteps(AvelVertexLayout layout, AvelNativeProgram.View view) {
        StringBuilder steps = new StringBuilder();
        if (!layout.isSodiumTerrain()) steps.append(AvelShaderResources.withDefines(AvelShaderResources.load("transform/vertex_main_opaque_vertex_alpha.glsl"), AvelMainWrapper.OPAQUE_VERTEX_ALPHA_DEFINES));
        switch (view) {
            case SCENE -> steps.append(AvelShaderResources.load("transform/vertex_main_rotate_baked_shade.glsl"));
            case FAR_GEOMETRY -> steps.append(AvelShaderResources.load("transform/vertex_main_shade_foreign_geometry.glsl"));
            case SKY -> steps.append(AvelShaderResources.withDefines(AvelShaderResources.load("transform/fragment_main_tint_sun_and_moon.glsl"), AvelMainWrapper.sunAndMoonDefines("avel_color")));
            case SHADOW, WEATHER -> {
            }
        }
        return steps.toString();
    }

    /**
     * GLSL statements raising {@code avel_uv2} of the vertex at {@code avel_position} to the dynamic light there, needing the
     * functions of {@link #dynamicLightFunctions()} and the locals {@code avel_staticBlockLightmap} and {@code avel_dynamicLightColor}.
     */
    static String lightmapSteps() {
        return AvelShaderResources.withDefines(AvelShaderResources.load("light/lightmap_vertex.glsl"), AvelMainWrapper.LIGHTMAP_DEFINES);
    }

    static String dynamicLightFunctions() {
        return AvelShaderResources.load(DYNAMIC_LIGHT_FUNCTIONS);
    }

    static String sceneEntityColor() {
        return "vec4 avel_sceneEntityColor(vec2 avel_uv1) {\n    vec4 avel_entityColor;\n" + AvelShaderResources.load("transform/vertex_main_forward_entity_color.glsl") + "    return avel_entityColor;\n}\n";
    }

    private static String sceneColor(AvelVertexLayout layout, AvelNativeProgram.View view) {
        return "vec4 avel_sceneColor(vec4 avel_color, vec3 avel_normal) {\n" + colorSteps(layout, view) + "    return avel_color;\n}\n";
    }

    private static String sceneUv2() {
        return dynamicLightFunctions() + "vec2 avel_sceneUv2(vec2 avel_uv2, vec3 avel_position) {\n    float avel_staticBlockLightmap;\n    vec4 avel_dynamicLightColor = vec4(0.0);\n" + lightmapSteps() + "    return avel_uv2;\n}\n";
    }

    private static AvelShaderVertexFormat format(String root, List<String> attributes, AvelShaderHostCode host) {
        return new AvelShaderVertexFormat(modules(root), attributes, host);
    }

    static List<AvelShaderModule> modules(String root) {
        return MODULES.computeIfAbsent(root, path -> AvelShaderVertexFormat.decodes(path, AvelVertexDecodes::source));
    }

    /**
     * Host code that starts with the layout's GLSL prelude, with the attributes and globals read from its text. The preludes are
     * GL only: they declare attributes and outputs the way the GL path binds them.
     */
    static AvelShaderHostCode hostCode(AvelVertexLayout layout, String glsl, String init, @Nullable String finish) {
        List<AvelShaderVertexFormat.Attribute> attributes = new ArrayList<>();
        Matcher attribute = ATTRIBUTE.matcher(glsl);
        while (attribute.find()) {
            int location = layout.attributes().indexOf(attribute.group(2));
            if (location >= 0) attributes.add(new AvelShaderVertexFormat.Attribute(attribute.group(2), (AvelShaderType.Numeric) AvelShaderTypes.named(attribute.group(1)), location));
        }
        return new AvelShaderHostCode(glsl, null, layout.glslVersion(), init, finish, Set.of(), attributes, declarations(glsl), List.of());
    }

    /** The uniforms, samplers and blocks host code declares, which the host binds by name. */
    static List<AvelShaderHostCode.Declaration> declarations(String glsl) {
        List<AvelShaderHostCode.Declaration> declarations = new ArrayList<>();
        Matcher global = GLOBAL.matcher(glsl);
        while (global.find()) {
            Matcher binding = BINDING.matcher(global.group(1) == null ? "" : global.group(1));
            int fixed = binding.find() ? Integer.parseInt(binding.group(1)) : -1;
            declarations.add(declaration(global.group(2), global.group(3), global.group(4), fixed));
        }
        return declarations;
    }

    /* A block is "uniform Name {" or "buffer Name {", where the second word is empty; a loose uniform is "uniform type name". */
    private static AvelShaderHostCode.Declaration declaration(String storage, String first, String second, int binding) {
        if (storage.equals("buffer")) return new AvelShaderHostCode.Declaration(AvelShaderHostCode.Kind.STORAGE_BUFFER, first, binding);
        if (second.isEmpty()) return new AvelShaderHostCode.Declaration(AvelShaderHostCode.Kind.UNIFORM_BLOCK, first, binding);
        AvelShaderHostCode.Kind kind = first.contains("sampler") ? AvelShaderHostCode.Kind.SAMPLER : AvelShaderHostCode.Kind.UNIFORM;
        return new AvelShaderHostCode.Declaration(kind, second, binding);
    }

    private static String source(String path) {
        return AvelShaderResources.load(path.substring(AvelShaderSession.HOST_NAMESPACE.length()));
    }
}

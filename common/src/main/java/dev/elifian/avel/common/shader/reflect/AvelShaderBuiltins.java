package dev.elifian.avel.common.shader.reflect;

import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.link.AvelShaderNames;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Maps the AvelSL stage built-ins ({@code BuiltinRef} names) to what a shader declares for them. Generated names carry the
 * {@link AvelShaderNames#GENERATED_PREFIX} so they never collide with pack names; the runtime finds them in the reflection.
 */
public final class AvelShaderBuiltins {
    /** Per-vertex inputs of tessellation and geometry stages, always indexed: {@code position.in[i]} is {@code gl_in[i].gl_Position}. */
    public static final String POSITION_IN = "position.in";
    /** The clip position; in tessellation control an indexed per-vertex output written as {@code gl_out[i].gl_Position}. */
    public static final String POSITION = "position";
    private static final String HOVER_PREFIX = "hover.";
    private static final String INTERPOLANT_PREFIX = AvelShaderNames.GENERATED_PREFIX + "io_";
    private static final String TARGET_OUTPUT_PREFIX = AvelShaderNames.GENERATED_PREFIX + "out_";
    private static final String TARGET_MACRO_PREFIX = AvelShaderNames.GENERATED_PREFIX + "target_";
    /* GLSL reserves names holding two underscores in a row, so a run of anything else becomes one. */
    private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^A-Za-z0-9]+");
    private static final Map<String, Builtin> BUILTINS = new HashMap<>();

    public enum Kind {
        /** A GLSL built-in variable. */
        VARIABLE,
        /** A raw vertex attribute a decode reads; its location comes from the vertex format the link specialized for. */
        VERTEX_INPUT,
        /** A value interpolated from a stage the host provides, such as the fullscreen coordinate. */
        INPUT,
        /** A fragment output the host reads. */
        OUTPUT,
        /** A uniform the host sets. */
        UNIFORM
    }

    /** A built-in; {@code location} is the attribute or input location and -1 for kinds without one. */
    public record Builtin(String name, Kind kind, String glslName, String vulkanName, int location) {
        public String glslName(AvelShaderTarget target) {
            return target.isVulkan ? this.vulkanName : this.glslName;
        }
    }

    static {
        variable(POSITION, "gl_Position");
        variable(POSITION_IN, "gl_in");
        add(new Builtin("vertex.id", Kind.VARIABLE, "gl_VertexID", "gl_VertexIndex", -1));
        add(new Builtin("vertex.instance", Kind.VARIABLE, "gl_InstanceID", "gl_InstanceIndex", -1));
        variable("fragment.coord", "gl_FragCoord");
        variable("fragment.depth", "gl_FragDepth");
        variable("fragment.front", "gl_FrontFacing");
        uniform(AvelShaderStageBuiltins.ALPHA_TESTED, "alphaTested");
        variable("compute.id", "gl_GlobalInvocationID");
        variable("compute.local", "gl_LocalInvocationID");
        variable("compute.group", "gl_WorkGroupID");
        variable("compute.index", "gl_LocalInvocationIndex");
        variable("compute.groups", "gl_NumWorkGroups");
        variable("tess.invocation", "gl_InvocationID");
        variable("tess.vertices", "gl_PatchVerticesIn");
        variable("tess.primitive", "gl_PrimitiveID");
        variable("tess.outer", "gl_TessLevelOuter");
        variable("tess.inner", "gl_TessLevelInner");
        variable("tess.coord", "gl_TessCoord");
        variable("geometry.primitive", "gl_PrimitiveIDIn");
        variable("geometry.invocation", "gl_InvocationID");
        variable(AvelShaderHostCode.ALBEDO, AvelShaderNames.GENERATED_PREFIX + "albedo");
        variable(AvelShaderHostCode.ALBEDO_LOD_BIAS, AvelShaderNames.GENERATED_PREFIX + "albedoLodBias");
        add(new Builtin("screen.uv", Kind.INPUT, AvelShaderNames.GENERATED_PREFIX + "screen_uv", AvelShaderNames.GENERATED_PREFIX + "screen_uv", 0));
        output("color");
        output("emission");
        output("screen.color");
        uniform("menu.time", "menu_time");
        uniform("menu.resolution", "menu_resolution");
        uniform("menu.mouse", "menu_mouse");
        uniform("menu.accent", "menu_accent");
    }

    private AvelShaderBuiltins() {
    }

    /**
     * Returns the built-in of a {@code BuiltinRef} name; {@code hover.<OPTION>} names are uniforms of any option and
     * {@code attribute.<NAME>} names raw vertex attributes.
     */
    public static Builtin of(String name) {
        Builtin builtin = BUILTINS.get(name);
        if (builtin != null) return builtin;
        if (name.startsWith(AvelShaderVertexFormat.ATTRIBUTE_PREFIX)) {
            String attribute = AvelShaderNames.GENERATED_PREFIX + "attribute_" + name.substring(AvelShaderVertexFormat.ATTRIBUTE_PREFIX.length());
            return new Builtin(name, Kind.VERTEX_INPUT, attribute, attribute, -1);
        }
        if (name.startsWith(HOVER_PREFIX)) {
            String uniform = AvelShaderNames.GENERATED_PREFIX + "hover_" + name.substring(HOVER_PREFIX.length());
            return new Builtin(name, Kind.UNIFORM, uniform, uniform, -1);
        }
        throw new IllegalArgumentException("Unknown built-in " + name);
    }

    /** Returns the GLSL name of a stage interpolant; equal source names give equal GLSL names in every stage. */
    public static String interpolantName(String name) {
        return INTERPOLANT_PREFIX + name;
    }

    /** Returns the GLSL name of the fragment output writing a target whose linked name is {@code target}. */
    public static String targetOutputName(String target) {
        return TARGET_OUTPUT_PREFIX + target;
    }

    /**
     * Returns the macro a fragment stage defines as the output at {@code location}. Linked target names cannot start with a
     * digit, so it never names a target's output.
     */
    public static String locationOutputMacro(int location) {
        return TARGET_OUTPUT_PREFIX + location;
    }

    /** Returns the macro a fragment stage that writes {@code target} defines as the target's output. */
    public static String targetMacro(SymbolId target) {
        String name = NOT_ALPHANUMERIC.matcher(target.module() + "_" + target.name()).replaceAll("_");
        int start = name.startsWith("_") ? 1 : 0;
        int end = name.endsWith("_") ? name.length() - 1 : name.length();
        return TARGET_MACRO_PREFIX + name.substring(start, end);
    }

    private static void variable(String name, String glslName) {
        add(new Builtin(name, Kind.VARIABLE, glslName, glslName, -1));
    }

    private static void uniform(String name, String suffix) {
        String glslName = AvelShaderNames.GENERATED_PREFIX + suffix;
        add(new Builtin(name, Kind.UNIFORM, glslName, glslName, -1));
    }

    private static void output(String name) {
        String glslName = AvelShaderNames.GENERATED_PREFIX + name.replace('.', '_');
        add(new Builtin(name, Kind.OUTPUT, glslName, glslName, -1));
    }

    private static void add(Builtin builtin) {
        BUILTINS.put(builtin.name(), builtin);
    }
}

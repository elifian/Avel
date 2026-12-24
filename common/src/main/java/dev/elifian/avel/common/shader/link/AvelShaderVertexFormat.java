package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * How one host vertex layout feeds the AvelSL vertex inputs. {@code attributes} are the raw attribute names the host binds,
 * the location of each being its index; blank names hold an unbound slot. {@code modules} are the checked decode module
 * first, then everything it imports. A read of {@code vertex.uv0} becomes a call of a function {@code vertexUv0} whose
 * parameter names are raw attribute names; the overload with the most parameters the layout binds wins, the root module
 * before its imports. An input no overload can be fed for reads its {@link AvelShaderVertexInput} default.
 * <p>
 * Decode modules may read the host prelude, such as {@code chunkOffset}; they are checked against a prelude without pack
 * specific constants, and a pack link reads the pack's own prelude, whose frame uniforms are the same. {@code hostCode}
 * defines the {@code extern} functions the decodes call; {@code fragmentHostCode} is the host code of the fragment stage of
 * a vertex and fragment program.
 * <p>
 * {@code scene} changes decoded inputs the way scene draws need, see {@link Scene}.
 * <p>
 * {@code fragmentGuard} is empty or a checked module first, then its imports, whose {@code bool isFragmentHidden(vec3)}
 * discards fragments before the entry of a vertex and fragment program runs; it takes the interpolated {@code xyz} of
 * {@code vertex.position}, the offset from the camera.
 */
public record AvelShaderVertexFormat(List<AvelShaderModule> modules, List<String> attributes, AvelShaderHostCode hostCode, Scene scene, AvelShaderHostCode fragmentHostCode, List<AvelShaderModule> fragmentGuard) {
    /** Path of the decode module that reads the vanilla elements as the host binds them, with no host uniform involved. */
    public static final String VANILLA_PATH = "@avel/vertex.avsl";
    /** Prefix of the {@code BuiltinRef} name a decode argument reads a raw attribute through: {@code attribute.UV2}. */
    public static final String ATTRIBUTE_PREFIX = "attribute.";
    static final String GUARD_FUNCTION = "isFragmentHidden";
    private static final String VANILLA_SOURCE = """
            // Vanilla vertex elements as the host binds them.
            vec4 vertexPosition(vec3 Position) { return vec4(Position, 1.0); }
            vec4 vertexColor(vec4 Color) { return Color; }
            vec2 vertexUv0(vec2 UV0) { return UV0; }
            vec2 vertexUv2(ivec2 UV2) { return (vec2(UV2) + 8.0) / 256.0; }
            vec3 vertexNormal(vec3 Normal) { return Normal; }
            ivec2 vertexEntity(ivec2 avel_Entity) { return avel_Entity; }
            vec2 vertexMidTex(vec2 avel_MidTexCoord) { return avel_MidTexCoord; }
            vec4 vertexMidBlock(vec4 avel_MidBlock) { return avel_MidBlock; }
            int vertexDhMaterial(int dhMaterial) { return dhMaterial; }
            vec4 vertexTangent(vec4 avel_Tangent) { return avel_Tangent; }
            """;
    private static final String PRELUDE_SOURCE = AvelHostPrelude.generate(false, List.of(), Map.of(), List.of());
    private static final List<AvelShaderModule> VANILLA = decodes(VANILLA_PATH, path -> null);
    /** Every vanilla element at a canonical location, for links that draw no host geometry. */
    public static final AvelShaderVertexFormat CANONICAL = vanilla(List.of("Position", "Color", "UV0", "UV2", "Normal", "avel_Entity", "avel_MidTexCoord", "avel_MidBlock", "dhMaterial", "avel_Tangent"));

    /** A raw attribute a link reads, with the AvelSL type of the decode parameter it feeds. */
    public record Attribute(String name, Numeric type, int location) {
    }

    /** The decode of one input under this format: the function and the attributes passed to it in parameter order. */
    public record Decode(AvelShaderModule module, Function function, List<Attribute> arguments) {
    }

    /**
     * What a scene draw does to the decoded inputs. {@code modules} is empty or a checked module first, then its imports; a
     * function of it named after an input, {@code sceneUv2} for {@code vertex.uv2}, takes inputs read as decoded, its
     * parameter names being the input names, and returns what the pack reads in place of that input. {@code definitions}
     * holds the GLSL of each {@code extern} function the module calls, by name, compiling for GL and Vulkan alike; a link
     * appends the definitions of the externs it reaches to the host code, and only those.
     */
    public record Scene(List<AvelShaderModule> modules, Map<String, String> definitions) {
        public static final Scene NONE = new Scene(List.of(), Map.of());

        public Scene {
            modules = List.copyOf(modules);
            definitions = Map.copyOf(definitions);
        }

        /** The function that changes {@code input}, or null when reads of it stay as decoded. */
        Function function(AvelShaderVertexInput input) {
            if (this.modules.isEmpty()) return null;
            for (Function function : this.modules.get(0).functions()) {
                if (function.name().equals(input.scene)) return function;
            }
            return null;
        }
    }

    public AvelShaderVertexFormat {
        modules = List.copyOf(modules);
        attributes = List.copyOf(attributes);
        fragmentGuard = List.copyOf(fragmentGuard);
    }

    /** A format of {@code modules}, {@code attributes} and the vertex host code {@code hostCode} alone. */
    public AvelShaderVertexFormat(List<AvelShaderModule> modules, List<String> attributes, AvelShaderHostCode hostCode) {
        this(modules, attributes, hostCode, Scene.NONE, AvelShaderHostCode.NONE, List.of());
    }

    public AvelShaderVertexFormat withFragmentGuard(List<AvelShaderModule> fragmentGuard) {
        return new AvelShaderVertexFormat(this.modules, this.attributes, this.hostCode, this.scene, this.fragmentHostCode, fragmentGuard);
    }

    public AvelShaderVertexFormat withHostCode(AvelShaderHostCode hostCode, AvelShaderHostCode fragmentHostCode) {
        return new AvelShaderVertexFormat(this.modules, this.attributes, hostCode, this.scene, fragmentHostCode, this.fragmentGuard);
    }

    public AvelShaderVertexFormat withScene(Scene scene) {
        return new AvelShaderVertexFormat(this.modules, this.attributes, this.hostCode, scene, this.fragmentHostCode, this.fragmentGuard);
    }

    /** A vanilla vertex format with {@code elementNames} in binding order, read as bound. */
    public static AvelShaderVertexFormat vanilla(List<String> elementNames) {
        return new AvelShaderVertexFormat(VANILLA, elementNames, AvelShaderHostCode.NONE);
    }

    /** Whether fragments read the entity colour the scene computes per vertex instead of the uniform. */
    boolean forwardsEntityColor() {
        return this.decode(AvelShaderVertexInput.OVERLAY) != null && this.scene.function(AvelShaderVertexInput.ENTITY_COLOR) != null;
    }

    /**
     * Checks the decode or fragment guard module {@code root} and returns it with the modules it imports. {@code sources} reads module text by
     * path; the host prelude and {@link #VANILLA_PATH} are provided here.
     *
     * @throws IllegalArgumentException if the module does not check, which is a bug in the host's source
     */
    public static List<AvelShaderModule> decodes(String root, AvelShaderSession.Sources sources) {
        AvelShaderSession.Sources withHost = path -> path.equals(AvelHostPrelude.PATH) ? PRELUDE_SOURCE : path.equals(VANILLA_PATH) ? VANILLA_SOURCE : sources.read(path);
        AvelShaderSession.Result result = new AvelShaderSession(withHost, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null))).check(root);
        if (!result.isClean()) throw new IllegalArgumentException("Host module " + root + " does not check: " + result.problems());
        List<AvelShaderModule> modules = new ArrayList<>();
        modules.add(result.modules().get(root));
        for (AvelShaderModule module : result.modules().values()) {
            if (!module.name().equals(root)) modules.add(module);
        }
        return modules;
    }

    /** Returns how {@code input} is read under this format, or null when the layout binds no attribute set a decode takes. */
    public Decode decode(AvelShaderVertexInput input) {
        for (AvelShaderModule module : this.modules) {
            Decode best = null;
            for (Function function : module.functions()) {
                if (!function.name().equals(input.decoder)) continue;
                List<Attribute> arguments = this.arguments(function);
                if (arguments == null || best != null && arguments.size() < best.arguments().size()) continue;
                if (best != null && arguments.size() == best.arguments().size()) throw new IllegalArgumentException(module.name() + " has two decodes of " + input.builtin + " for " + this.attributes);
                best = new Decode(module, function, arguments);
            }
            if (best != null) return best;
        }
        return null;
    }

    private List<Attribute> arguments(Function function) {
        List<Attribute> arguments = new ArrayList<>(function.parameters().size());
        for (Local parameter : function.parameters()) {
            int location = this.attributes.indexOf(parameter.name());
            if (location < 0) return null;
            arguments.add(new Attribute(parameter.name(), (Numeric) parameter.type(), location));
        }
        return arguments;
    }
}

package dev.elifian.avel.common.shader.link;

import java.util.List;
import java.util.Set;

/**
 * GLSL a host puts in front of a stage: of a vertex stage whose decode calls {@code extern} functions of the host's own
 * modules, or of a stage the host runs code of its own around. The text defines those functions under their declared names
 * and declares whatever else it reads; it may read the prelude's frame uniforms by their GLSL names, and the linker declares
 * every one it names. {@code #extension} lines move behind the version line. A fragment stage writes
 * {@code #define avel_out_<location>} for each of its outputs and {@code #define avel_target_<target>} for each target it
 * writes in front of the text, so the text can test which outputs the stage has.
 *
 * @param glsl the text for GL targets
 * @param vulkan the text for Vulkan targets, null when the host has none, which makes a Vulkan emit fail
 * @param glslVersion the lowest GLSL version the GL text compiles under, {@link #ANY_GLSL_VERSION} for every target
 * @param init a {@code void} function of the text the main calls first, null for none
 * @param finish a {@code void} function of the text the main calls last, after the entry wrote its outputs, null for none;
 *        a stage takes text with a finish whether or not it reaches an extern. The finish may run the entry again through a
 *        prototype of {@link #ENTRY}
 * @param values the {@code BuiltinRef}s the fragment text keeps in globals for the linker: {@link #ALBEDO} replaces each
 *        lookup of {@code gtexture}, {@link #ALBEDO_LOD_BIAS} biases it in place of a value the vertex stage forwards
 * @param attributes the vertex attributes the text declares itself, reported by reflection
 * @param declarations the uniforms, blocks and samplers the text declares itself, which the host binds by these names
 * @param outputs the {@code vec4} fragment outputs the text writes, which reflection declares after the stage's own
 */
public record AvelShaderHostCode(String glsl, String vulkan, int glslVersion, String init, String finish, Set<String> values, List<AvelShaderVertexFormat.Attribute> attributes, List<Declaration> declarations, List<String> outputs) {
    public static final int ANY_GLSL_VERSION = 0;
    /** The function the entry's body becomes when the text has a finish. */
    public static final String ENTRY = AvelShaderNames.GENERATED_PREFIX + "entry";
    /** The {@code BuiltinRef} a lookup of {@code gtexture} becomes when the host code replaces the albedo. */
    public static final String ALBEDO = "host.albedo";
    /** The {@code BuiltinRef} of the albedo LOD bias a fragment text receives from its vertex text. */
    public static final String ALBEDO_LOD_BIAS = "host.albedoLodBias";

    /** A format whose decodes call no host function. */
    public static final AvelShaderHostCode NONE = new AvelShaderHostCode("", "", ANY_GLSL_VERSION, null, null, Set.of(), List.of(), List.of(), List.of());

    public enum Kind {
        UNIFORM, UNIFORM_BLOCK, STORAGE_BUFFER, SAMPLER
    }

    /** One global of the host text; {@code binding} is the block binding or texture unit the text fixes, -1 for none. */
    public record Declaration(Kind kind, String name, int binding) {
    }

    public AvelShaderHostCode {
        values = Set.copyOf(values);
        attributes = List.copyOf(attributes);
        declarations = List.copyOf(declarations);
        outputs = List.copyOf(outputs);
    }

    /** Host text of the same GLSL for every target, such as a function over a built-in both APIs share. */
    public static AvelShaderHostCode everywhere(String glsl) {
        return new AvelShaderHostCode(glsl, glsl, ANY_GLSL_VERSION, null, null, Set.of(), List.of(), List.of(), List.of());
    }

    /** This host code followed by {@code glsl}, which compiles for GL and Vulkan alike. */
    AvelShaderHostCode followedBy(String glsl) {
        return new AvelShaderHostCode(this.glsl + glsl, this.vulkan == null ? null : this.vulkan + glsl, this.glslVersion, this.init, this.finish, this.values, this.attributes, this.declarations, this.outputs);
    }
}

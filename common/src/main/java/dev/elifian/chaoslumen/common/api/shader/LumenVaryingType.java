package dev.elifian.chaoslumen.common.api.shader;

/**
 * GLSL type of a value the vertex hooks of a {@link LumenShaderInjection} pass to its fragment hooks. Integer types
 * are declared {@code flat}, as GLSL requires.
 */
public enum LumenVaryingType {
    FLOAT("float", false),
    VEC2("vec2", false),
    VEC3("vec3", false),
    VEC4("vec4", false),
    INT("int", true),
    IVEC2("ivec2", true),
    IVEC3("ivec3", true),
    IVEC4("ivec4", true),
    UINT("uint", true),
    UVEC2("uvec2", true),
    UVEC3("uvec3", true),
    UVEC4("uvec4", true);

    private final String glslName;
    private final boolean isInteger;

    LumenVaryingType(String glslName, boolean isInteger) {
        this.glslName = glslName;
        this.isInteger = isInteger;
    }

    /** The type as written in GLSL, for example {@code vec3}. */
    public String glslName() {
        return this.glslName;
    }

    /** Whether the type holds integers and therefore cannot be interpolated. */
    public boolean isInteger() {
        return this.isInteger;
    }
}

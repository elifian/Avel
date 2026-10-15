package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * GLSL type of a value the vertex hooks of a LumenShaderInjection pass to its fragment hooks. Integer types
 * are declared flat, as GLSL requires.
 */
@ChaosApi.Since("0.1.0")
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

    public String glslName() {
        return this.glslName;
    }

    /** Whether the type holds integers and therefore cannot be interpolated. */
    public boolean isInteger() {
        return this.isInteger;
    }
}

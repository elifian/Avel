package dev.elifian.avel.common.avsl.compile;

import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import java.util.List;

public record AvslCoreShader(String id, String programName, String definition, String vertexSource, String fragmentSource, AvelProgramFamily family, AvelShaderInjection injection, List<DrawUniform> drawUniforms) {
    public record DrawUniform(String vanillaName, String glslName) {
    }

    public record UniformBlock(List<Member> members, int size) {
    }

    public record Member(String name, String type, int offset, List<Float> defaults) {
    }
}

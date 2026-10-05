package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import java.util.List;
import java.util.Map;

public record LumenTransformContext(LumenProgramKind kind, LumenVertexLayout vertexLayout, int[] drawBuffers,
        Map<String, String> customUniforms, List<LumenShaderInjection> injections, String glslVersion,
        int maxGlslVersion, Map<String, String> constantOverrides, LumenGbufferLayout gbuffer, boolean isAlphaTested,
        boolean writesSwayMotion) {
}

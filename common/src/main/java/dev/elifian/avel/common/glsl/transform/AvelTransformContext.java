package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import java.util.List;
import java.util.Map;

public record AvelTransformContext(AvelProgramKind kind, AvelVertexLayout vertexLayout, int[] drawBuffers, Map<String, String> customUniforms, List<AvelShaderInjection> injections, String glslVersion, int maxGlslVersion, Map<String, String> constantOverrides, AvelGbufferLayout gbuffer, boolean isAlphaTested, boolean writesSwayMotion, boolean reducesTrigonometry) {
}

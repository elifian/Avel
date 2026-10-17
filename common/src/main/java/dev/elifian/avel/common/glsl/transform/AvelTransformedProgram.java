package dev.elifian.avel.common.glsl.transform;

import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.util.List;
import java.util.Map;

public record AvelTransformedProgram(Map<AvelShaderStage, String> stages, Map<String, String> samplerTypes,
        Map<String, Integer> bindings,
        Map<String, Integer> outputs, boolean usesFrameBlock, boolean usesCustomBlock, List<String> hooks,
        List<String> warnings, List<String> errors, List<String> unknownUniforms,
        boolean writesSwayMotion) {
}

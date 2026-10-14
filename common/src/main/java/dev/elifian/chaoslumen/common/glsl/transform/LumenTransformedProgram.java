package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.util.List;
import java.util.Map;

public record LumenTransformedProgram(Map<LumenShaderStage, String> stages, Map<String, String> samplerTypes,
        Map<String, Integer> bindings,
        Map<String, Integer> outputs, boolean usesFrameBlock, boolean usesCustomBlock, List<String> hooks,
        List<String> warnings, List<String> errors, List<String> unknownUniforms,
        boolean writesSwayMotion) {
}

package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelGraphShader;
import java.util.List;
import java.util.Map;

/**
 * Program a built-in or mod node runs, for {@code AvelPrograms.register}.
 *
 * @param samplers graph resource id or host texture name of each sampler the source declares
 * @param colorOutputs resource ids its fragment outputs write in location order; empty to derive them from its draw buffers
 */
public record AvelEffectProgram(AvelGraphShader shader, AvelProgramSource source, Map<String, String> samplers, List<String> colorOutputs) {
    public AvelEffectProgram {
        samplers = Map.copyOf(samplers);
        colorOutputs = List.copyOf(colorOutputs);
    }
}

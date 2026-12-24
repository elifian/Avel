package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import java.util.Map;
import java.util.Set;

/**
 * Graph of a classic pack with the facts of the import the runtime needs later.
 *
 * @param stages pass groups the frame runs
 * @param samplers sampler sources of every program the graph runs, resolved with the written-buffer mask of its node
 * @param farPrograms addon programs the far class draws run; the pack composes the geometry of their sources itself, so
 *     its depth stays out of the scene depth
 */
public record AvelIrisGraph(AvelGraphPipeline pipeline, AvelPassStages stages, Map<AvelProgramSource, Map<String, String>> samplers, Set<String> farPrograms) {
    public AvelIrisGraph {
        samplers = Map.copyOf(samplers);
        farPrograms = Set.copyOf(farPrograms);
    }
}

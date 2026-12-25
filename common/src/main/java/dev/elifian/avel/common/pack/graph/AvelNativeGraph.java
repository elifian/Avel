package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A native pack loaded for one dimension: its pipeline, the plan compiled from it for that dimension, the linked stages of
 * every enabled node's shader, and the frame settings of its {@code shadow} and {@code world} blocks.
 *
 * @param modules every checked module, the root last; scene programs relink from them for each vertex format and element set
 * @param specialization what {@code programs} were linked with, vertex inputs at their canonical locations
 * @param reloadOptions live options whose change needs a new load, because a scene pass condition or a frame setting
 *        reads them; a change of any other live option only sets its parameter or uniform
 * @param warnings passes turned off because the target lacks a feature their shader needs; the frame stays whole without them
 * @param materials ids of the pack's {@code blocks}, {@code items} and {@code entities} declarations, the values its shaders compare
 *        {@code vertex.entity}, {@code entityId} and {@code heldItemId} with
 */
public record AvelNativeGraph(AvelGraphPipeline pipeline, AvelFramePlan plan, Map<AvelGraphShader, List<AvelLinkedShader>> programs, List<AvelShaderModule> modules, AvelShaderSpecialization specialization, AvelNativeShadowSettings shadow, AvelNativeWorldSettings world, Set<SymbolId> reloadOptions, List<AvelShaderProblem> warnings, AvelMaterials materials) {
    public AvelNativeGraph {
        programs = Map.copyOf(programs);
        modules = List.copyOf(modules);
        reloadOptions = Set.copyOf(reloadOptions);
        warnings = List.copyOf(warnings);
    }
}

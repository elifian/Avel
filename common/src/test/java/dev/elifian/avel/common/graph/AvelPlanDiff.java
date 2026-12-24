package dev.elifian.avel.common.graph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What an executor must rebuild to go from one plan to another. Live parameter values never appear here; they reach
 * the shaders through {@link AvelPlanState#parameters()}.
 *
 * @param nodes nodes added or whose work or accesses changed; their pipelines and bindings are rebuilt
 * @param removedNodes nodes no longer in the plan
 * @param resources resources added, removed, or whose definition or residency changed
 * @param isAllocationChanged whether the physical textures differ, so memory is reallocated
 * @param isScheduleChanged whether the steps, their conditions, barriers, flips, segments or texture assignment differ
 */
public record AvelPlanDiff(Set<String> nodes, Set<String> removedNodes, Set<String> resources, boolean isAllocationChanged, boolean isScheduleChanged) {
    public AvelPlanDiff {
        nodes = Set.copyOf(nodes);
        removedNodes = Set.copyOf(removedNodes);
        resources = Set.copyOf(resources);
    }

    /** Step without its work, so a shader change alone doesn't count as a schedule change. */
    private record StepShape(String node, AvelPlanCondition condition, List<AvelPlanAccess> accesses, List<AvelPlanAttachment> attachments, List<AvelPlanBarrier> barriers, List<Integer> flipsAfter) {
    }

    public static AvelPlanDiff between(AvelFramePlan before, AvelFramePlan after) {
        Map<String, AvelGraphNode> beforeNodes = nodes(before);
        Map<String, AvelGraphNode> afterNodes = nodes(after);
        Set<String> nodes = new LinkedHashSet<>();
        for (AvelGraphNode node : afterNodes.values()) {
            AvelGraphNode previous = beforeNodes.get(node.id());
            if (previous == null || !previous.work().equals(node.work()) || !previous.accesses().equals(node.accesses())) nodes.add(node.id());
        }
        Set<String> removedNodes = new LinkedHashSet<>(beforeNodes.keySet());
        removedNodes.removeAll(afterNodes.keySet());
        Set<String> resources = new LinkedHashSet<>();
        Map<String, AvelPlanResource> beforeResources = resources(before);
        Map<String, AvelPlanResource> afterResources = resources(after);
        for (AvelPlanResource resource : afterResources.values()) {
            AvelPlanResource previous = beforeResources.get(resource.id());
            if (previous == null || !previous.definition().equals(resource.definition()) || previous.residency() != resource.residency()) resources.add(resource.id());
        }
        for (String id : beforeResources.keySet()) {
            if (!afterResources.containsKey(id)) resources.add(id);
        }
        boolean isAllocationChanged = !allocations(before).equals(allocations(after));
        return new AvelPlanDiff(nodes, removedNodes, resources, isAllocationChanged, !schedule(before).equals(schedule(after)));
    }

    public boolean isEmpty() {
        return this.nodes.isEmpty() && this.removedNodes.isEmpty() && this.resources.isEmpty() && !this.isAllocationChanged && !this.isScheduleChanged;
    }

    private static Map<String, AvelGraphNode> nodes(AvelFramePlan plan) {
        Map<String, AvelGraphNode> nodes = new HashMap<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run) nodes.put(run.node().id(), run.node());
        }
        return nodes;
    }

    private static Map<String, AvelPlanResource> resources(AvelFramePlan plan) {
        Map<String, AvelPlanResource> resources = new HashMap<>();
        for (AvelPlanResource resource : plan.resources()) resources.put(resource.id(), resource);
        return resources;
    }

    private static List<AvelGraphResource> allocations(AvelFramePlan plan) {
        List<AvelGraphResource> allocations = new ArrayList<>();
        for (AvelPlanTexture texture : plan.textures()) allocations.add(texture.allocation());
        return allocations;
    }

    private static List<Object> schedule(AvelFramePlan plan) {
        List<Object> schedule = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run) schedule.add(new StepShape(run.node().id(), run.condition(), run.accesses(), run.attachments(), run.barriers(), run.flipsAfter()));
            else schedule.add(step);
        }
        for (AvelGraphAnchor anchor : AvelGraphAnchor.values()) schedule.add(plan.segment(anchor));
        for (AvelPlanResource resource : plan.resources()) schedule.add(resource.textures());
        schedule.addAll(plan.flags());
        for (AvelGraphParameter parameter : plan.parameters()) schedule.add(parameter.id());
        return schedule;
    }
}

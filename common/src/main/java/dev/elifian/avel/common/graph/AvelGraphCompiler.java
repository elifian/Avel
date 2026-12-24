package dev.elifian.avel.common.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Compiles a pipeline into a frame plan: validation, condition folding, dead node removal, ordering against the host
 * segments, ping-pong, history rings, lifetimes and aliasing, barriers, load and store actions and merged clears.
 */
public final class AvelGraphCompiler {
    private AvelGraphCompiler() {
    }

    /**
     * Compiles pipeline for one dimension; non-live parameters and dimension conditions fold here.
     *
     * <p>Precondition: camera scene draws are declared in host order relative to the nodes they exchange data with,
     * since declaration order is program order. A front-end that declares, say, a weather draw before the terrain draw
     * gets a host order contradiction; pack loaders sort scene nodes into host order before calling this.
     *
     * @throws AvelGraphException with every problem when the pipeline is invalid
     */
    public static AvelFramePlan compile(AvelGraphPipeline pipeline, String dimension) {
        List<AvelGraphProblem> problems = AvelGraphValidator.validate(pipeline);
        if (!problems.isEmpty()) throw new AvelGraphException(problems);
        List<AvelGraphNode> nodes = new ArrayList<>();
        List<AvelGraphCondition> conditions = new ArrayList<>();
        for (AvelGraphNode node : pipeline.nodes()) {
            if (!node.isEnabled()) continue;
            AvelGraphCondition condition = fold(node.condition(), pipeline, dimension);
            if (condition instanceof AvelGraphCondition.Never) continue;
            nodes.add(node);
            conditions.add(condition);
        }
        boolean[] isLive = markLive(pipeline, nodes, conditions);
        List<AvelGraphNode> liveNodes = new ArrayList<>();
        List<AvelGraphCondition> liveConditions = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            if (!isLive[i]) continue;
            liveNodes.add(nodes.get(i));
            liveConditions.add(conditions.get(i));
        }
        AvelGraphScheduler.Schedule schedule = AvelGraphScheduler.schedule(pipeline, liveNodes, liveConditions);
        return new AvelGraphPlanBuilder(pipeline, dimension, schedule).build();
    }

    /** Folds non-live parameters and the dimension; the result is ALWAYS, NEVER, or a condition on flags and live parameters only. */
    static AvelGraphCondition fold(AvelGraphCondition condition, AvelGraphPipeline pipeline, String dimension) {
        if (condition instanceof AvelGraphCondition.Parameter reference) {
            AvelGraphParameter parameter = pipeline.parameter(reference.id());
            if (parameter.isLive()) return condition;
            return parameter.value() != 0.0 ? AvelGraphCondition.ALWAYS : AvelGraphCondition.NEVER;
        }
        if (condition instanceof AvelGraphCondition.Dimension reference) return reference.id().equals(dimension) ? AvelGraphCondition.ALWAYS : AvelGraphCondition.NEVER;
        if (condition instanceof AvelGraphCondition.Not not) {
            AvelGraphCondition operand = fold(not.operand(), pipeline, dimension);
            if (operand instanceof AvelGraphCondition.Always) return AvelGraphCondition.NEVER;
            if (operand instanceof AvelGraphCondition.Never) return AvelGraphCondition.ALWAYS;
            return new AvelGraphCondition.Not(operand);
        }
        if (condition instanceof AvelGraphCondition.All all) return foldJunction(all.operands(), pipeline, dimension, true);
        if (condition instanceof AvelGraphCondition.Any any) return foldJunction(any.operands(), pipeline, dimension, false);
        return condition;
    }

    private static AvelGraphCondition foldJunction(List<AvelGraphCondition> operands, AvelGraphPipeline pipeline, String dimension, boolean isConjunction) {
        AvelGraphCondition absorbing = isConjunction ? AvelGraphCondition.NEVER : AvelGraphCondition.ALWAYS;
        AvelGraphCondition neutral = isConjunction ? AvelGraphCondition.ALWAYS : AvelGraphCondition.NEVER;
        List<AvelGraphCondition> folded = new ArrayList<>();
        for (AvelGraphCondition operand : operands) {
            AvelGraphCondition result = fold(operand, pipeline, dimension);
            if (result.equals(absorbing)) return absorbing;
            if (!result.equals(neutral)) folded.add(result);
        }
        if (folded.isEmpty()) return neutral;
        if (folded.size() == 1) return folded.get(0);
        return isConjunction ? new AvelGraphCondition.All(folded) : new AvelGraphCondition.Any(folded);
    }

    /**
     * Reports whether a write replaces every element of the resource whenever the node runs, so earlier writes can't
     * show through: an unblended full-viewport fullscreen draw or a copy, from an unconditional node.
     */
    static boolean covers(AvelGraphNode node, AvelGraphCondition condition, AvelGraphAccess access) {
        if (!(condition instanceof AvelGraphCondition.Always) || access.age() != 0) return false;
        if (node.work() instanceof AvelGraphWork.Copy) return access.usage() == AvelGraphUsage.COPY_TARGET;
        if (!(node.work() instanceof AvelGraphWork.Fullscreen fullscreen)) return false;
        return access.usage() == AvelGraphUsage.COLOR_ATTACHMENT && fullscreen.viewport().isFull() && !fullscreen.raster().blendFor(access.resource()).isEnabled();
    }

    /**
     * Marks nodes whose writes reach the frame's output. Roots are writers of host resources and pinned nodes; a live
     * node keeps alive the writers its reads and partial writes may see, walking back in program order to the first
     * covering write, and around the frame for persistent resources.
     */
    private static boolean[] markLive(AvelGraphPipeline pipeline, List<AvelGraphNode> nodes, List<AvelGraphCondition> conditions) {
        boolean[] isLive = new boolean[nodes.size()];
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        for (int i = 0; i < nodes.size(); i++) {
            if (!isRoot(pipeline, nodes.get(i))) continue;
            isLive[i] = true;
            pending.add(i);
        }
        while (!pending.isEmpty()) {
            int reader = pending.poll();
            AvelGraphNode node = nodes.get(reader);
            for (AvelGraphAccess access : node.accesses()) {
                boolean seesEarlier = access.usage().reads() || (access.usage().writes() && !covers(node, conditions.get(reader), access));
                if (!seesEarlier) continue;
                for (int writer : producers(pipeline, nodes, conditions, reader, access)) {
                    if (isLive[writer]) continue;
                    isLive[writer] = true;
                    pending.add(writer);
                }
            }
        }
        return isLive;
    }

    private static boolean isRoot(AvelGraphPipeline pipeline, AvelGraphNode node) {
        if (node.pin() instanceof AvelGraphPin.Classic) return true;
        for (AvelGraphAccess access : node.accesses()) {
            if (access.usage().writes() && pipeline.resource(access.resource()).origin() == AvelGraphResource.Origin.HOST) return true;
        }
        return false;
    }

    private static List<Integer> producers(AvelGraphPipeline pipeline, List<AvelGraphNode> nodes, List<AvelGraphCondition> conditions, int reader, AvelGraphAccess access) {
        List<Integer> producers = new ArrayList<>();
        String resource = access.resource();
        if (access.age() > 0) {
            for (int i = 0; i < nodes.size(); i++) {
                if (AvelGraphValidator.writesNow(nodes.get(i).accesses(), resource)) producers.add(i);
            }
            return producers;
        }
        for (int i = reader - 1; i >= 0; i--) {
            if (addProducer(producers, nodes, conditions, i, resource)) return producers;
        }
        if (!pipeline.resource(resource).isPersistent()) return producers;
        for (int i = nodes.size() - 1; i > reader; i--) {
            if (addProducer(producers, nodes, conditions, i, resource)) return producers;
        }
        return producers;
    }

    /** Adds the node when it writes resource; returns true when that write covers everything earlier. */
    private static boolean addProducer(List<Integer> producers, List<AvelGraphNode> nodes, List<AvelGraphCondition> conditions, int index, String resource) {
        AvelGraphNode node = nodes.get(index);
        boolean isCovering = false;
        boolean writes = false;
        for (AvelGraphAccess access : node.accesses()) {
            if (!access.resource().equals(resource) || access.age() != 0 || !access.usage().writes()) continue;
            writes = true;
            isCovering |= covers(node, conditions.get(index), access);
        }
        if (writes) producers.add(index);
        return isCovering;
    }
}

package dev.elifian.avel.common.gui.pipeline;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.graph.AvelPassStages;
import dev.elifian.avel.common.runtime.edit.AvelPipelineEdits;
import dev.elifian.avel.common.runtime.frame.AvelGraphFrame;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The nodes of an edited pipeline as the editor lists them: execution order, stage, state and edits. */
public final class AvelPipelineView {
    public enum State {
        ON, OFF, SKIPPED, FAILED
    }

    /** @param owners owners of the other edits that change the node, the player's excluded */
    public record Entry(AvelGraphNode node, AvelStage stage, State state, List<String> reads, List<String> writes, List<String> owners) {
    }

    private AvelPipelineView() {
    }

    /**
     * Entries of edited: nodes the plan runs in its order, every other node right after the node it follows in program
     * order. Without a plan every node keeps program order and counts as skipped.
     *
     * @param others every edit applied to the pipeline that is not the player's, failed program disables included
     */
    public static List<Entry> entries(AvelGraphPipeline edited, AvelFramePlan plan, List<AvelGraphEdit> others) {
        Set<String> failed = new HashSet<>();
        for (AvelGraphEdit edit : others) {
            if (edit.owner().equals(AvelPlanLifecycle.FAILED_OWNER) && edit.operation() instanceof AvelGraphOperation.Disable disable) failed.add(disable.node());
        }
        List<Entry> entries = new ArrayList<>();
        AvelStage stage = null;
        for (AvelGraphNode node : order(edited, plan)) {
            AvelStage named = AvelGraphFrame.stageOf(node.id());
            stage = named != null ? named : AvelPassStages.stageOf(edited, node, stage);
            State state = stateOf(node, plan, failed);
            entries.add(new Entry(node, stage, state, resources(node, true), resources(node, false), owners(node.id(), others)));
        }
        return entries;
    }

    private static List<AvelGraphNode> order(AvelGraphPipeline edited, AvelFramePlan plan) {
        List<AvelGraphNode> order = new ArrayList<>();
        if (plan != null) {
            for (AvelPlanStep step : plan.steps()) {
                if (step instanceof AvelPlanStep.Run run && edited.node(run.node().id()) != null) order.add(edited.node(run.node().id()));
            }
        }
        Set<AvelGraphNode> planned = new HashSet<>(order);
        int after = -1;
        for (AvelGraphNode node : edited.nodes()) {
            if (planned.contains(node)) after = order.indexOf(node);
            else order.add(++after, node);
        }
        return order;
    }

    private static State stateOf(AvelGraphNode node, AvelFramePlan plan, Set<String> failed) {
        if (failed.contains(node.id())) return State.FAILED;
        if (!node.isEnabled()) return State.OFF;
        return plan == null || plan.stepOf(node.id()) < 0 ? State.SKIPPED : State.ON;
    }

    private static List<String> resources(AvelGraphNode node, boolean isRead) {
        Set<String> ids = new LinkedHashSet<>();
        for (AvelGraphAccess access : node.accesses()) {
            if (isRead ? access.usage().reads() : access.usage().writes()) ids.add(access.resource());
        }
        return List.copyOf(ids);
    }

    private static List<String> owners(String node, List<AvelGraphEdit> others) {
        Set<String> owners = new LinkedHashSet<>();
        for (AvelGraphEdit edit : others) {
            if (AvelPipelineEdits.isOfNode(edit.operation().target(), node)) owners.add(edit.owner());
        }
        return List.copyOf(owners);
    }
}

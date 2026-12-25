package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphPosition;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphWork;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Pass groups of a pack's graph by the stage the mod API reports for them, so mod passes find their place without
 * knowing the pack's format. The importer of a classic pack fills it from the program names, {@link #ofNative} from the
 * order of a native pack's passes.
 */
public record AvelPassStages(Map<AvelStage, Stage> byStage) {
    public AvelPassStages {
        byStage = Collections.unmodifiableMap(new EnumMap<>(byStage));
    }

    /**
     * Stages of a native graph: every pass is one step under its own name, or one per segment it draws in, scene draws in
     * the stage of their geometry and free passes in the stage between the draws around them.
     *
     * @param finalNode pass that writes the frame output, the only step of the final stage
     */
    public static AvelPassStages ofNative(AvelGraphPipeline pipeline, String finalNode) {
        Map<AvelStage, List<Step>> steps = new EnumMap<>(AvelStage.class);
        for (AvelStage stage : AvelStage.values()) steps.put(stage, new ArrayList<>());
        AvelStage stage = null;
        for (AvelGraphNode node : pipeline.nodes()) {
            stage = stageOf(pipeline, node, stage);
            steps.get(node.id().equals(finalNode) ? AvelStage.FINAL : stage).add(new Step(AvelNativeGraphLoader.passName(node.id()), node.id(), node.id()));
        }
        Map<AvelStage, Stage> stages = new EnumMap<>(AvelStage.class);
        steps.forEach((key, group) -> stages.put(key, new Stage(null, group.stream().map(Step::first).toList(), group)));
        return new AvelPassStages(stages);
    }

    /** Stage of a node by its geometry, or for a free pass the stage that follows the one before it. */
    public static AvelStage stageOf(AvelGraphPipeline pipeline, AvelGraphNode node, @Nullable AvelStage previous) {
        if (node.work() instanceof AvelGraphWork.SceneDraw draw) {
            if (!(pipeline.view(draw.view()) instanceof AvelGraphView.Camera)) return AvelStage.SHADOW;
            AvelGraphAnchor anchor = pipeline.anchorOf(node);
            return anchor == AvelGraphAnchor.TRANSLUCENT || anchor == AvelGraphAnchor.REST ? AvelStage.GBUFFERS_TRANSLUCENT : AvelStage.GBUFFERS_OPAQUE;
        }
        if (previous == null) return AvelStage.PREPARE;
        return switch (previous) {
            case SHADOW -> AvelStage.SHADOW_COMPUTE;
            case GBUFFERS_OPAQUE -> AvelStage.DEFERRED;
            case GBUFFERS_TRANSLUCENT -> AvelStage.COMPOSITE;
            default -> previous;
        };
    }

    /**
     * Edit position of a mod pass point: a named pass wraps its
     * whole step, a stage start follows the group's pre-flip, a stage end follows its last node. A group without nodes
     * stands at a segment boundary.
     *
     * @return null where mod passes never run: a stage without a pass group, or a pass the pack lacks
     */
    public AvelGraphPosition position(AvelPassPoint point) {
        Stage stage = this.byStage.get(point.stage());
        if (stage == null) return null;
        if (point.pass() != null) {
            for (Step step : stage.steps()) {
                if (!step.name().equals(point.pass())) continue;
                return point.isAfter() ? new AvelGraphPosition.Node(step.last(), AvelGraphOperation.Placement.AFTER) : new AvelGraphPosition.Node(step.first(), AvelGraphOperation.Placement.BEFORE);
            }
            return null;
        }
        if (stage.nodes().isEmpty()) return boundary(point.stage());
        if (point.isAfter()) return new AvelGraphPosition.Node(stage.nodes().get(stage.nodes().size() - 1), AvelGraphOperation.Placement.AFTER);
        if (stage.preFlip() != null) return new AvelGraphPosition.Node(stage.preFlip(), AvelGraphOperation.Placement.AFTER);
        return new AvelGraphPosition.Node(stage.nodes().get(0), AvelGraphOperation.Placement.BEFORE);
    }

    /** Points sharing a stage in execution order: start, each step before and after, end. */
    public int rank(AvelPassPoint point) {
        if (point.pass() == null) return point.isAfter() ? Integer.MAX_VALUE : Integer.MIN_VALUE;
        Stage stage = this.byStage.get(point.stage());
        List<Step> steps = stage == null ? List.of() : stage.steps();
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).name().equals(point.pass())) return 2 * i + (point.isAfter() ? 1 : 0);
        }
        return 0;
    }

    /** Stage that runs a step; the step must exist. */
    public AvelStage stageOf(String step) {
        for (Map.Entry<AvelStage, Stage> stage : this.byStage.entrySet()) {
            for (Step candidate : stage.getValue().steps()) {
                if (candidate.name().equals(step)) return stage.getKey();
            }
        }
        throw new IllegalArgumentException("No stage runs " + step);
    }

    /** Ids of the nodes of a step in program order within each stage, empty when the pack lacks it. */
    public List<String> nodes(String step) {
        List<String> nodes = new ArrayList<>();
        for (Stage stage : this.byStage.values()) {
            for (Step candidate : stage.steps()) {
                if (candidate.name().equals(step)) nodes.addAll(stage.nodes().subList(stage.nodes().indexOf(candidate.first()), stage.nodes().indexOf(candidate.last()) + 1));
            }
        }
        return nodes;
    }

    /** Segment boundary an empty group runs at: before the opaque scene, before translucents, or after everything. */
    private static AvelGraphPosition boundary(AvelStage stage) {
        return switch (stage) {
            case DEFERRED -> new AvelGraphPosition.Anchor(AvelGraphAnchor.TRANSLUCENT, AvelGraphOperation.Placement.BEFORE);
            case COMPOSITE, FINAL -> new AvelGraphPosition.Anchor(AvelGraphAnchor.REST, AvelGraphOperation.Placement.AFTER);
            case SETUP, BEGIN, SHADOW, SHADOW_COMPUTE, PREPARE, GBUFFERS_OPAQUE, GBUFFERS_TRANSLUCENT -> new AvelGraphPosition.Anchor(AvelGraphAnchor.OPAQUE_TERRAIN, AvelGraphOperation.Placement.BEFORE);
        };
    }

    /**
     * @param preFlip id of the group's pre-flip node, or null
     * @param nodes ids of the group's nodes in program order
     */
    public record Stage(String preFlip, List<String> nodes, List<Step> steps) {
        public Stage {
            nodes = List.copyOf(nodes);
            steps = List.copyOf(steps);
        }
    }

    /** Pass step under the name the runtime reports for it, with its first and last node. */
    public record Step(String name, String first, String last) {
    }
}

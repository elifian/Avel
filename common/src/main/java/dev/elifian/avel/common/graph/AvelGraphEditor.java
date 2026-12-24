package dev.elifian.avel.common.graph;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies edits over a pipeline. Per target only the winning edit applies: the highest priority, then the latest;
 * losers of other owners are reported as conflicts, earlier edits of the winner's owner are superseded silently.
 * Winners apply in ascending priority; a stale edit is reported and skipped, never fatal. Edits of one owner at one
 * priority form an overlay that applies whole, its inserts first so its other edits may use what they bring, and an
 * overlay that would break compilation is reported on each of its edits and skipped.
 */
public final class AvelGraphEditor {
    private final String dimension;
    private final List<AvelGraphEditProblem> problems = new ArrayList<>();

    private AvelGraphEditor(String dimension) {
        this.dimension = dimension;
    }

    /**
     * @param dimension dimension every edited pipeline must compile for
     * @throws AvelGraphException when base itself doesn't compile
     */
    public static AvelGraphEditResult apply(AvelGraphPipeline base, List<AvelGraphEdit> edits, String dimension) {
        AvelGraphCompiler.compile(base, dimension);
        AvelGraphEditor editor = new AvelGraphEditor(dimension);
        AvelGraphPipeline pipeline = base;
        List<AvelGraphEdit> winners = editor.winners(edits);
        int overlayStart = 0;
        for (int i = 1; i <= winners.size(); i++) {
            if (i < winners.size() && isSameOverlay(winners.get(overlayStart), winners.get(i))) continue;
            pipeline = editor.applyOverlay(pipeline, winners.subList(overlayStart, i));
            overlayStart = i;
        }
        return new AvelGraphEditResult(pipeline, editor.problems);
    }

    private static boolean isSameOverlay(AvelGraphEdit first, AvelGraphEdit edit) {
        return first.owner().equals(edit.owner()) && first.priority() == edit.priority();
    }

    private List<AvelGraphEdit> winners(List<AvelGraphEdit> edits) {
        Map<String, Integer> winnerByTarget = new HashMap<>();
        for (int i = 0; i < edits.size(); i++) {
            String target = edits.get(i).operation().target();
            Integer current = winnerByTarget.get(target);
            if (current == null || edits.get(i).priority() >= edits.get(current).priority()) winnerByTarget.put(target, i);
        }
        List<Integer> winners = new ArrayList<>();
        for (int i = 0; i < edits.size(); i++) {
            AvelGraphEdit edit = edits.get(i);
            int winner = winnerByTarget.get(edit.operation().target());
            if (winner == i) {
                winners.add(i);
                continue;
            }
            AvelGraphEdit winning = edits.get(winner);
            if (!winning.owner().equals(edit.owner())) problem(edit, AvelGraphEditProblem.Kind.CONFLICT, "overridden by '" + winning.owner() + "' at priority " + winning.priority());
        }
        Map<String, Integer> overlayStart = new HashMap<>();
        for (int i : winners) overlayStart.putIfAbsent(edits.get(i).priority() + ":" + edits.get(i).owner(), i);
        winners.sort(Comparator.<Integer>comparingInt(i -> edits.get(i).priority()).thenComparingInt(i -> overlayStart.get(edits.get(i).priority() + ":" + edits.get(i).owner())).thenComparingInt(i -> i));
        List<AvelGraphEdit> ordered = new ArrayList<>();
        for (int i : winners) ordered.add(edits.get(i));
        return ordered;
    }

    private void problem(AvelGraphEdit edit, AvelGraphEditProblem.Kind kind, String message) {
        this.problems.add(new AvelGraphEditProblem(edit, kind, message));
    }

    /** Returns the pipeline with the overlay applied, or pipeline unchanged when the overlay breaks compilation. */
    private AvelGraphPipeline applyOverlay(AvelGraphPipeline pipeline, List<AvelGraphEdit> overlay) {
        List<AvelGraphEdit> ordered = new ArrayList<>(overlay);
        ordered.sort(Comparator.comparingInt(edit -> edit.operation() instanceof AvelGraphOperation.Insert ? 0 : 1));
        AvelGraphPipeline edited = pipeline;
        List<AvelGraphEdit> applied = new ArrayList<>();
        for (AvelGraphEdit edit : ordered) {
            AvelGraphPipeline next = edit(edited, edit);
            if (next == null) continue;
            edited = next;
            applied.add(edit);
        }
        if (applied.isEmpty()) return pipeline;
        try {
            AvelGraphCompiler.compile(edited, this.dimension);
            return edited;
        } catch (AvelGraphException exception) {
            String reason = exception.problems().get(0).toString();
            for (AvelGraphEdit edit : applied) problem(edit, AvelGraphEditProblem.Kind.INVALID, reason);
            return pipeline;
        }
    }

    private AvelGraphPipeline edit(AvelGraphPipeline pipeline, AvelGraphEdit edit) {
        AvelGraphOperation operation = edit.operation();
        if (operation instanceof AvelGraphOperation.SetParameter set) return setParameter(pipeline, edit, set);
        if (operation instanceof AvelGraphOperation.Enable enable) return setEnabled(pipeline, edit, enable.node(), true);
        if (operation instanceof AvelGraphOperation.Disable disable) return setEnabled(pipeline, edit, disable.node(), false);
        if (operation instanceof AvelGraphOperation.Insert insert) return insert(pipeline, edit, insert);
        if (operation instanceof AvelGraphOperation.Replace replace) return replaceNode(pipeline, edit, replace.node().id(), replace.node());
        if (operation instanceof AvelGraphOperation.Remove remove) return replaceNode(pipeline, edit, remove.node(), null);
        if (operation instanceof AvelGraphOperation.Move move) return move(pipeline, edit, move);
        if (operation instanceof AvelGraphOperation.Connect connect) return connect(pipeline, edit, connect);
        if (operation instanceof AvelGraphOperation.Rebind rebind) return rebind(pipeline, edit, rebind);
        return changeResource(pipeline, edit, ((AvelGraphOperation.ChangeResource) operation).resource());
    }

    private AvelGraphPipeline setParameter(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphOperation.SetParameter set) {
        AvelGraphParameter parameter = pipeline.parameter(set.parameter());
        if (parameter == null) {
            problem(edit, AvelGraphEditProblem.Kind.STALE, "unknown parameter '" + set.parameter() + "'");
            return null;
        }
        String rejection = parameter.rejects(set.value());
        if (rejection != null) {
            problem(edit, AvelGraphEditProblem.Kind.INVALID, "parameter '" + set.parameter() + "': " + rejection);
            return null;
        }
        List<AvelGraphParameter> parameters = new ArrayList<>(pipeline.parameters());
        parameters.set(parameters.indexOf(parameter), parameter.withValue(set.value()));
        return pipeline.withParameters(parameters);
    }

    private AvelGraphPipeline setEnabled(AvelGraphPipeline pipeline, AvelGraphEdit edit, String node, boolean isEnabled) {
        int index = nodeIndex(pipeline, edit, node);
        if (index < 0) return null;
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.set(index, nodes.get(index).withEnabled(isEnabled));
        return pipeline.withNodes(nodes);
    }

    private AvelGraphPipeline insert(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphOperation.Insert insert) {
        int index = insertionIndex(pipeline, edit, insert.position());
        if (index < 0) return null;
        if (pipeline.node(insert.node().id()) != null) {
            problem(edit, AvelGraphEditProblem.Kind.INVALID, "node '" + insert.node().id() + "' already exists");
            return null;
        }
        List<AvelGraphResource> resources = new ArrayList<>(pipeline.resources());
        for (AvelGraphResource resource : insert.resources()) {
            AvelGraphResource existing = pipeline.resource(resource.id());
            if (existing == null) {
                resources.add(resource);
            } else if (!existing.equals(resource)) {
                problem(edit, AvelGraphEditProblem.Kind.INVALID, "resource '" + resource.id() + "' already exists with another definition");
                return null;
            }
        }
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.add(index, insert.node());
        return pipeline.withResources(resources).withNodes(nodes);
    }

    private AvelGraphPipeline move(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphOperation.Move move) {
        int index = nodeIndex(pipeline, edit, move.node());
        if (index < 0) return null;
        if (move.position() instanceof AvelGraphPosition.Node neighbour && neighbour.node().equals(move.node())) {
            problem(edit, AvelGraphEditProblem.Kind.INVALID, "node '" + move.node() + "' cannot move next to itself");
            return null;
        }
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        AvelGraphNode node = nodes.remove(index);
        int target = insertionIndex(pipeline.withNodes(nodes), edit, move.position());
        if (target < 0) return null;
        nodes.add(target, node);
        return pipeline.withNodes(nodes);
    }

    private int insertionIndex(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphPosition position) {
        if (position instanceof AvelGraphPosition.Node node && nodeIndex(pipeline, edit, node.node()) < 0) return -1;
        return insertionIndex(pipeline, position);
    }

    /** Index in program order a node inserted at position takes; -1 when position names a node pipeline lacks. */
    public static int insertionIndex(AvelGraphPipeline pipeline, AvelGraphPosition position) {
        boolean isBefore = position.placement() == AvelGraphOperation.Placement.BEFORE;
        if (position instanceof AvelGraphPosition.Node node) {
            int neighbour = pipeline.nodeIndex(node.node());
            if (neighbour < 0) return -1;
            return isBefore ? neighbour : neighbour + 1;
        }
        AvelGraphAnchor anchor = ((AvelGraphPosition.Anchor) position).anchor();
        int lastEarlier = -1;
        int first = -1;
        int last = -1;
        int firstLater = -1;
        List<AvelGraphNode> nodes = pipeline.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            AvelGraphAnchor drawn = pipeline.anchorOf(nodes.get(i));
            if (drawn == null) continue;
            int order = drawn.compareTo(anchor);
            if (order < 0) {
                lastEarlier = i;
            } else if (order == 0) {
                if (first < 0) first = i;
                last = i;
            } else if (firstLater < 0) {
                firstLater = i;
            }
        }
        if (first >= 0) return isBefore ? first : last + 1;
        if (lastEarlier >= 0) return lastEarlier + 1;
        return firstLater >= 0 ? firstLater : nodes.size();
    }

    /** Replaces the node with this id by replacement, or removes it when replacement is null. */
    private AvelGraphPipeline replaceNode(AvelGraphPipeline pipeline, AvelGraphEdit edit, String node, AvelGraphNode replacement) {
        int index = nodeIndex(pipeline, edit, node);
        if (index < 0) return null;
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        if (replacement == null) nodes.remove(index);
        else nodes.set(index, replacement);
        return pipeline.withNodes(nodes);
    }

    private AvelGraphPipeline connect(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphOperation.Connect connect) {
        int index = nodeIndex(pipeline, edit, connect.node());
        if (index < 0) return null;
        if (pipeline.resource(connect.access().resource()) == null) {
            problem(edit, AvelGraphEditProblem.Kind.STALE, "unknown resource '" + connect.access().resource() + "'");
            return null;
        }
        AvelGraphNode node = pipeline.nodes().get(index);
        if (node.accesses().contains(connect.access())) {
            problem(edit, AvelGraphEditProblem.Kind.INVALID, "node '" + node.id() + "' already declares this access");
            return null;
        }
        List<AvelGraphAccess> accesses = new ArrayList<>(node.accesses());
        accesses.add(connect.access());
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.set(index, node.withAccesses(accesses));
        return pipeline.withNodes(nodes);
    }

    private AvelGraphPipeline rebind(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphOperation.Rebind rebind) {
        int index = nodeIndex(pipeline, edit, rebind.node());
        if (index < 0) return null;
        AvelGraphResource replacement = pipeline.resource(rebind.replacement());
        if (replacement == null) {
            problem(edit, AvelGraphEditProblem.Kind.STALE, "unknown resource '" + rebind.replacement() + "'");
            return null;
        }
        AvelGraphNode node = pipeline.nodes().get(index);
        List<AvelGraphAccess> accesses = new ArrayList<>(node.accesses());
        boolean isRebound = false;
        for (int i = 0; i < accesses.size(); i++) {
            AvelGraphAccess access = accesses.get(i);
            if (!access.resource().equals(rebind.resource()) || !access.usage().isBinding()) continue;
            accesses.set(i, access.rebound(replacement));
            isRebound = true;
        }
        if (!isRebound) {
            problem(edit, AvelGraphEditProblem.Kind.STALE, "node '" + node.id() + "' no longer binds '" + rebind.resource() + "'");
            return null;
        }
        List<AvelGraphNode> nodes = new ArrayList<>(pipeline.nodes());
        nodes.set(index, node.withAccesses(accesses));
        return pipeline.withNodes(nodes);
    }

    private AvelGraphPipeline changeResource(AvelGraphPipeline pipeline, AvelGraphEdit edit, AvelGraphResource resource) {
        AvelGraphResource existing = pipeline.resource(resource.id());
        if (existing == null) {
            problem(edit, AvelGraphEditProblem.Kind.STALE, "unknown resource '" + resource.id() + "'");
            return null;
        }
        List<AvelGraphResource> resources = new ArrayList<>(pipeline.resources());
        resources.set(resources.indexOf(existing), resource);
        return pipeline.withResources(resources);
    }

    private int nodeIndex(AvelGraphPipeline pipeline, AvelGraphEdit edit, String node) {
        int index = pipeline.nodeIndex(node);
        if (index < 0) problem(edit, AvelGraphEditProblem.Kind.STALE, "unknown node '" + node + "'");
        return index;
    }
}

package dev.elifian.avel.common.graph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Orders live nodes. Camera-view scene draws of one segment form a unit the host runs as a block, in host class order;
 * every other node is a unit of its own. Units are ordered by the hazards of program order, by the declaration order
 * of pinned nodes and by the fixed order of the segments; among ready units the earliest declared runs first.
 */
final class AvelGraphScheduler {
    private static final AvelGraphAnchor[] ANCHORS = AvelGraphAnchor.values();
    private static final int SEGMENTS = ANCHORS.length;

    /** Nodes in run order with their folded conditions, and each segment's range of node positions. */
    record Schedule(List<AvelGraphNode> nodes, List<AvelGraphCondition> conditions, List<Span> segments) {
    }

    /** Node positions from first inclusive to end exclusive; an empty span sits where the host reaches it. */
    record Span(int first, int end) {
        boolean isEmpty() {
            return this.first == this.end;
        }
    }

    private enum Reason {
        DATA, PIN, ANCHOR
    }

    /** Constraint that unit fromUnit runs before toUnit; nodes are positions in program order, -1 for anchor edges. */
    private record Edge(int fromUnit, int toUnit, int fromNode, int toNode, String resource, Reason reason) {
    }

    private final AvelGraphPipeline pipeline;
    private final List<AvelGraphNode> nodes;
    private final List<AvelGraphCondition> conditions;
    private final AvelGraphAnchor[] anchors;
    private final int[] unitOf;
    private final int[] nodeOfUnit;
    private final List<Map<Integer, Edge>> outgoing = new ArrayList<>();
    private final List<AvelGraphProblem> problems = new ArrayList<>();

    private AvelGraphScheduler(AvelGraphPipeline pipeline, List<AvelGraphNode> nodes, List<AvelGraphCondition> conditions) {
        this.pipeline = pipeline;
        this.nodes = nodes;
        this.conditions = conditions;
        this.anchors = new AvelGraphAnchor[nodes.size()];
        this.unitOf = new int[nodes.size()];
        int units = SEGMENTS;
        for (int i = 0; i < nodes.size(); i++) {
            this.anchors[i] = this.pipeline.anchorOf(nodes.get(i));
            this.unitOf[i] = this.anchors[i] != null ? this.anchors[i].ordinal() : units++;
        }
        this.nodeOfUnit = new int[units];
        Arrays.fill(this.nodeOfUnit, -1);
        for (int i = 0; i < nodes.size(); i++) {
            if (this.anchors[i] == null) this.nodeOfUnit[this.unitOf[i]] = i;
        }
        for (int i = 0; i < units; i++) this.outgoing.add(new LinkedHashMap<>());
    }

    /** @throws AvelGraphException when segment members sample each other against host order or the units form a cycle */
    static Schedule schedule(AvelGraphPipeline pipeline, List<AvelGraphNode> nodes, List<AvelGraphCondition> conditions) {
        AvelGraphScheduler scheduler = new AvelGraphScheduler(pipeline, nodes, conditions);
        scheduler.addDataEdges();
        scheduler.addPinEdges();
        for (int i = 1; i < SEGMENTS; i++) scheduler.addEdge(new Edge(i - 1, i, -1, -1, null, Reason.ANCHOR));
        if (!scheduler.problems.isEmpty()) throw new AvelGraphException(scheduler.problems);
        return scheduler.layout(scheduler.sortUnits());
    }

    private void addDataEdges() {
        Map<String, Integer> lastWriter = new HashMap<>();
        Map<String, List<Integer>> readers = new HashMap<>();
        for (int i = 0; i < this.nodes.size(); i++) {
            AvelGraphNode node = this.nodes.get(i);
            Set<String> reads = new LinkedHashSet<>();
            Set<String> writes = new LinkedHashSet<>();
            for (AvelGraphAccess access : node.accesses()) {
                if (access.age() != 0) continue;
                if (access.usage().reads()) reads.add(access.resource());
                if (access.usage().writes()) writes.add(access.resource());
            }
            if (node.pin() instanceof AvelGraphPin.Classic classic) writes.addAll(classic.flipsAfter());
            for (String resource : reads) {
                Integer writer = lastWriter.get(resource);
                if (writer != null) addDataEdge(writer, i, resource, true);
            }
            for (String resource : writes) {
                Integer writer = lastWriter.get(resource);
                if (writer != null) addDataEdge(writer, i, resource, false);
                for (int reader : readers.getOrDefault(resource, List.of())) {
                    if (reader != i) addDataEdge(reader, i, resource, false);
                }
            }
            for (String resource : writes) {
                lastWriter.put(resource, i);
                readers.remove(resource);
            }
            for (String resource : reads) {
                if (!writes.contains(resource)) readers.computeIfAbsent(resource, key -> new ArrayList<>()).add(i);
            }
        }
    }

    /**
     * Members of one segment compose through the host's draw order, so only a member sampling what another member
     * drew constrains them, and the host order must already satisfy it.
     */
    private void addDataEdge(int from, int to, String resource, boolean isReadAfterWrite) {
        if (this.unitOf[from] != this.unitOf[to]) {
            addEdge(new Edge(this.unitOf[from], this.unitOf[to], from, to, resource, Reason.DATA));
            return;
        }
        if (!isReadAfterWrite || !samples(this.nodes.get(to), resource)) return;
        AvelGraphGeometry last = filter(from).last();
        AvelGraphGeometry first = filter(to).first();
        if (last.ordinal() < first.ordinal()) return;
        this.problems.add(new AvelGraphProblem(this.nodes.get(to).id(), resource, "samples what node '" + this.nodes.get(from).id() + "' draws, but the host draws " + first + " before it finishes " + last));
    }

    private void addPinEdges() {
        int previous = -1;
        for (int i = 0; i < this.nodes.size(); i++) {
            if (!(this.nodes.get(i).pin() instanceof AvelGraphPin.Classic)) continue;
            if (previous >= 0 && this.unitOf[previous] != this.unitOf[i]) addEdge(new Edge(this.unitOf[previous], this.unitOf[i], previous, i, null, Reason.PIN));
            previous = i;
        }
    }

    private void addEdge(Edge edge) {
        this.outgoing.get(edge.fromUnit()).putIfAbsent(edge.toUnit(), edge);
    }

    private List<Integer> sortUnits() {
        int units = this.outgoing.size();
        int[] priority = new int[units];
        Arrays.fill(priority, Integer.MAX_VALUE);
        for (int i = 0; i < this.nodes.size(); i++) priority[this.unitOf[i]] = Math.min(priority[this.unitOf[i]], i);
        // An empty segment follows the previous one at once, so the host reaches it at its earliest legal point.
        for (int i = 0; i < SEGMENTS; i++) {
            if (priority[i] == Integer.MAX_VALUE) priority[i] = i == 0 ? -1 : priority[i - 1];
        }
        int[] indegree = new int[units];
        for (Map<Integer, Edge> edges : this.outgoing) {
            for (int target : edges.keySet()) indegree[target]++;
        }
        PriorityQueue<Integer> ready = new PriorityQueue<>(Comparator.<Integer>comparingInt(unit -> priority[unit]).thenComparingInt(unit -> unit));
        for (int i = 0; i < units; i++) {
            if (indegree[i] == 0) ready.add(i);
        }
        List<Integer> order = new ArrayList<>();
        while (!ready.isEmpty()) {
            int unit = ready.poll();
            order.add(unit);
            for (int target : this.outgoing.get(unit).keySet()) {
                if (--indegree[target] == 0) ready.add(target);
            }
        }
        if (order.size() < units) throw new AvelGraphException(List.of(cycleProblem(indegree)));
        return order;
    }

    /** Walks incoming edges among unsorted units, each of which has one, until a unit repeats. */
    private AvelGraphProblem cycleProblem(int[] indegree) {
        List<List<Edge>> incoming = new ArrayList<>();
        for (int i = 0; i < indegree.length; i++) incoming.add(new ArrayList<>());
        int start = -1;
        for (int i = 0; i < indegree.length; i++) {
            if (indegree[i] == 0) continue;
            if (start < 0) start = i;
            for (Edge edge : this.outgoing.get(i).values()) {
                if (indegree[edge.toUnit()] > 0) incoming.get(edge.toUnit()).add(edge);
            }
        }
        Map<Integer, Integer> seenAt = new HashMap<>();
        List<Edge> path = new ArrayList<>();
        int unit = start;
        while (!seenAt.containsKey(unit)) {
            seenAt.put(unit, path.size());
            Edge edge = incoming.get(unit).get(0);
            path.add(edge);
            unit = edge.fromUnit();
        }
        List<Edge> cycle = new ArrayList<>(path.subList(seenAt.get(unit), path.size()));
        Collections.reverse(cycle);
        boolean isAgainstHost = false;
        String node = null;
        String resource = null;
        StringBuilder chain = new StringBuilder(unitName(cycle.get(0).fromUnit(), cycle.get(0).fromNode()));
        for (Edge edge : cycle) {
            chain.append(" -> ").append(unitName(edge.toUnit(), edge.toNode()));
            if (edge.reason() == Reason.DATA) chain.append(" through '").append(edge.resource()).append("'");
            else if (edge.reason() == Reason.PIN) chain.append(" by pinned order");
            else chain.append(" by host order");
            isAgainstHost |= edge.reason() == Reason.ANCHOR;
            if (node == null && edge.toNode() >= 0) node = this.nodes.get(edge.toNode()).id();
            if (resource == null) resource = edge.resource();
        }
        String prefix = isAgainstHost ? "contradicts the host order of opaque terrain, opaque objects, solid hand, screen gap, translucent draws and translucent hand; " : "";
        return new AvelGraphProblem(node, resource, prefix + "the nodes form a cycle: " + chain);
    }

    private String unitName(int unit, int node) {
        if (unit >= SEGMENTS) return "'" + this.nodes.get(this.nodeOfUnit[unit]).id() + "'";
        if (node < 0) return "host " + ANCHORS[unit] + " segment";
        return "'" + this.nodes.get(node).id() + "' in host " + ANCHORS[unit] + " segment";
    }

    private Schedule layout(List<Integer> order) {
        List<List<Integer>> members = new ArrayList<>();
        for (int i = 0; i < SEGMENTS; i++) members.add(new ArrayList<>());
        for (int i = 0; i < this.nodes.size(); i++) {
            if (this.anchors[i] != null) members.get(this.anchors[i].ordinal()).add(i);
        }
        Comparator<Integer> hostOrder = Comparator.<Integer>comparingInt(i -> filter(i).first().ordinal()).thenComparingInt(i -> ((AvelGraphWork.SceneDraw) this.nodes.get(i).work()).order()).thenComparingInt(i -> i);
        List<AvelGraphNode> ordered = new ArrayList<>();
        List<AvelGraphCondition> orderedConditions = new ArrayList<>();
        Span[] segments = new Span[SEGMENTS];
        for (int unit : order) {
            if (unit >= SEGMENTS) {
                ordered.add(this.nodes.get(this.nodeOfUnit[unit]));
                orderedConditions.add(this.conditions.get(this.nodeOfUnit[unit]));
                continue;
            }
            int first = ordered.size();
            List<Integer> segment = members.get(unit);
            segment.sort(hostOrder);
            for (int i : segment) {
                ordered.add(this.nodes.get(i));
                orderedConditions.add(this.conditions.get(i));
            }
            segments[unit] = new Span(first, ordered.size());
        }
        return new Schedule(ordered, orderedConditions, List.of(segments));
    }

    private AvelGraphDrawFilter filter(int node) {
        return ((AvelGraphWork.SceneDraw) this.nodes.get(node).work()).filter();
    }

    private static boolean samples(AvelGraphNode node, String resource) {
        for (AvelGraphAccess access : node.accesses()) {
            if (access.resource().equals(resource) && access.age() == 0 && access.usage().isSnapshotRead()) return true;
        }
        return false;
    }
}

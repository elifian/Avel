package dev.elifian.avel.common.graph;

/** Place in program order where an inserted node goes. */
public sealed interface AvelGraphPosition permits AvelGraphPosition.Node, AvelGraphPosition.Anchor {
    AvelGraphOperation.Placement placement();

    /** Next to a node; stays valid while the node is disabled or replaced, since both keep its id and place. */
    record Node(String node, AvelGraphOperation.Placement placement) implements AvelGraphPosition {
    }

    /**
     * Before the first or after the last main-view scene draw of a segment. A segment without draws stands between
     * the draws of the segments around it, so the position falls after the last draw of an earlier segment.
     */
    record Anchor(AvelGraphAnchor anchor, AvelGraphOperation.Placement placement) implements AvelGraphPosition {
    }
}

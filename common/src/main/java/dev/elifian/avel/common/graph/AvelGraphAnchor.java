package dev.elifian.avel.common.graph;

/**
 * Segment of main-view geometry the host issues at a fixed point of its frame: opaque terrain, opaque objects, the
 * solid hand, then a gap where screen work may run, then translucent draws, then the translucent hand. The host
 * finishes a segment before it starts the next, so the boundaries are fixed host points even though the draws inside
 * one segment may interleave. Each segment runs as one block; free nodes run before, between or after segments,
 * never inside one, and a node between two segments breaks the host's render pass there.
 */
public enum AvelGraphAnchor {
    OPAQUE_TERRAIN, OPAQUE_OBJECTS, HAND, TRANSLUCENT, REST
}

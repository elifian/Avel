package dev.elifian.avel.common.graph;

import java.util.List;

/**
 * Steps from first inclusive to end exclusive that the host runs while it issues one geometry segment. An empty
 * segment has first equal to end, at the point where the host reaches it.
 *
 * <p>The host issues any number of batches of each member and may interleave members, so the segment is one unit for
 * memory and synchronization: every resource a member uses is live for the whole segment, clears happen before it, and
 * barriers run before its first batch, unconditionally. Several barriers on one resource with different usages
 * mean the resource stays in one state that fits all of them for the whole segment.
 *
 * @param barriers barriers the executor issues before the host's first batch of the segment
 */
public record AvelPlanSegment(int first, int end, List<AvelPlanBarrier> barriers) {
    public AvelPlanSegment {
        barriers = List.copyOf(barriers);
    }

    public boolean isEmpty() {
        return this.first == this.end;
    }

    public boolean contains(int step) {
        return step >= this.first && step < this.end;
    }
}

package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelGraphAnchor;

/**
 * GPU side of {@link AvelFrameExecutor}: records what its walk decides, by step index into the plan. The executor has
 * already tested conditions and listeners and owns the flips; this side issues barriers and records work. Render
 * thread only.
 */
public interface AvelPlanWork {
    /** Opens a block of free steps that run back to back; the host state is captured here and restored by {@link #endFree}. */
    void beginFree();

    void endFree();

    /** Issues the barriers of a free {@code Run} step, then records its work. */
    void run(int step);

    /** Issues the barriers of a {@code Clear} step, then clears its resources. */
    void clear(int step);

    /** Issues the barriers of a segment before the host's first batch in it. */
    void segmentBarriers(AvelGraphAnchor anchor);

    /** Issues the barriers of a segment member before the host's first batch of that member. */
    void memberBarriers(int step);
}

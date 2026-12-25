package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanSegment;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.graph.AvelPlanStep;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Walks one plan through a frame. Host phases open the plan's segments in anchor order; the free steps before a
 * segment run when the host first reaches it, so every step runs at most once per frame and in plan order.
 *
 * <p>Opening an anchor runs the free steps up to its segment and moves past the segment. A phase whose anchor is at or
 * before the furthest one reached is ignored: phases entered twice or out of order, and phases of a region scene,
 * never run a step early or again. A skipped segment is walked past like any free step span, so the clears before it
 * still happen. A step whose condition fails or whose listener cancels it neither runs nor flips.
 *
 * <p>Render thread only. The cursor is this object's; pair sides and the frame counter belong to the
 * {@link AvelPlanState} it was built with, which it flips and rotates.
 */
public final class AvelFrameExecutor {
    /** Hooks around each free {@code Run} step that does work, for mod pass events and profiler scopes. */
    public interface Listener {
        Listener NONE = new Listener() {
            @Override
            public boolean beforeStep(int step) {
                return true;
            }

            @Override
            public void afterStep(int step) {
            }
        };

        /** Returns false to skip the step and its flips. */
        boolean beforeStep(int step);

        void afterStep(int step);
    }

    private static final int NO_ANCHOR = -1;

    private final AvelFramePlan plan;
    private final AvelPlanState state;
    private final AvelPlanWork work;
    private final Listener listener;
    private final int stepCount;
    private final @Nullable AvelPlanStep.Run[] runs;
    private final @Nullable AvelGraphAnchor[] memberAnchors;
    private final boolean[] isBatchSeen;
    private int cursor;
    private @Nullable AvelGraphAnchor openAnchor;
    private int furthestAnchor = NO_ANCHOR;
    private boolean isSegmentPending;
    private boolean isBlockOpen;
    private int regionDepth;
    private int strayBatches;

    public AvelFrameExecutor(AvelFramePlan plan, AvelPlanState state, AvelPlanWork work, Listener listener) {
        this.plan = plan;
        this.state = state;
        this.work = work;
        this.listener = listener;
        List<AvelPlanStep> steps = plan.steps();
        this.stepCount = steps.size();
        this.runs = new AvelPlanStep.Run[this.stepCount];
        for (int i = 0; i < this.stepCount; i++) {
            if (steps.get(i) instanceof AvelPlanStep.Run run) this.runs[i] = run;
        }
        this.memberAnchors = new AvelGraphAnchor[this.stepCount];
        for (AvelGraphAnchor anchor : AvelGraphAnchor.values()) {
            AvelPlanSegment segment = plan.segment(anchor);
            for (int step = segment.first(); step < segment.end(); step++) this.memberAnchors[step] = anchor;
        }
        this.isBatchSeen = new boolean[this.stepCount];
    }

    /** Reacts to a host phase; ignored while a region scene renders. */
    public void enterPhase(AvelWorldPhase phase) {
        if (this.regionDepth > 0) return;
        switch (phase) {
            case FRAME_BEGIN -> beginFrame();
            case SKY, TERRAIN_OPAQUE -> open(AvelGraphAnchor.OPAQUE_TERRAIN);
            case ENTITIES, BLOCK_ENTITIES, DESTROY_OVERLAY -> open(AvelGraphAnchor.OPAQUE_OBJECTS);
            case HAND -> open(AvelGraphAnchor.HAND);
            case DEFERRED -> runGap();
            case ENTITIES_TRANSLUCENT, TERRAIN_TRANSLUCENT, TRIPWIRE, CLOUDS, WEATHER, WORLD_BORDER -> open(AvelGraphAnchor.TRANSLUCENT);
            case PARTICLES -> {
            }
            case HAND_TRANSLUCENT -> open(AvelGraphAnchor.REST);
            case COMPOSITE -> closeRest();
            case FINAL -> runRest();
            case FRAME_END -> this.state.endFrame();
        }
    }

    /** Starts a region scene; phases are ignored until the matching {@link #endRegion()}. */
    public void beginRegion() {
        this.regionDepth++;
    }

    public void endRegion() {
        this.regionDepth--;
    }

    /**
     * Issues the barriers a host batch of a segment member needs, once per segment and once per member; call before
     * binding each batch. A batch of a member whose segment isn't open draws without them and counts as stray.
     */
    public void beforeBatch(int step) {
        AvelGraphAnchor anchor = this.memberAnchors[step];
        if (anchor == null || anchor != this.openAnchor) {
            this.strayBatches++;
            return;
        }
        if (this.isSegmentPending) {
            this.isSegmentPending = false;
            this.work.segmentBarriers(anchor);
        }
        if (!this.isBatchSeen[step]) {
            this.isBatchSeen[step] = true;
            this.work.memberBarriers(step);
        }
    }

    /** Reports whether a {@code Run} step's condition holds this frame; batches of a member that fails draw nothing. */
    public boolean isActive(int step) {
        return this.runs[step].condition().test(this.state);
    }

    public @Nullable AvelGraphAnchor openAnchor() {
        return this.openAnchor;
    }

    /** Returns the batches of this frame that arrived outside their member's open segment. */
    public int strayBatches() {
        return this.strayBatches;
    }

    private void beginFrame() {
        this.cursor = 0;
        this.openAnchor = null;
        this.furthestAnchor = NO_ANCHOR;
        this.strayBatches = 0;
        runFree(this.plan.segment(AvelGraphAnchor.OPAQUE_TERRAIN).first());
    }

    private void open(AvelGraphAnchor anchor) {
        AvelPlanSegment segment = this.plan.segment(anchor);
        if (anchor.ordinal() <= this.furthestAnchor || segment.first() < this.cursor) return;
        closeSegment();
        runFree(segment.first());
        this.cursor = segment.end();
        this.openAnchor = anchor;
        this.furthestAnchor = anchor.ordinal();
        this.isSegmentPending = true;
        Arrays.fill(this.isBatchSeen, segment.first(), segment.end(), false);
    }

    /** Deferred work: everything between the hand and the translucent segment. */
    private void runGap() {
        if (this.furthestAnchor >= AvelGraphAnchor.TRANSLUCENT.ordinal()) return;
        closeSegment();
        runFree(this.plan.segment(AvelGraphAnchor.TRANSLUCENT).first());
        this.furthestAnchor = AvelGraphAnchor.HAND.ordinal();
    }

    private void closeRest() {
        closeSegment();
        this.furthestAnchor = AvelGraphAnchor.REST.ordinal();
    }

    private void runRest() {
        closeRest();
        runFree(this.stepCount);
    }

    /** Ends the open segment; members whose condition held flip their pairs now that the host is done with them. */
    private void closeSegment() {
        if (this.openAnchor == null) return;
        AvelPlanSegment segment = this.plan.segment(this.openAnchor);
        this.openAnchor = null;
        for (int step = segment.first(); step < segment.end(); step++) {
            AvelPlanStep.Run run = this.runs[step];
            if (run != null && !run.flipsAfter().isEmpty() && run.condition().test(this.state)) this.state.flip(run.flipsAfter());
        }
    }

    /** Runs the free steps from the cursor up to end, skipping segment members, as one host state block. */
    private void runFree(int end) {
        for (; this.cursor < end; this.cursor++) {
            int step = this.cursor;
            if (this.memberAnchors[step] != null) continue;
            AvelPlanStep.Run run = this.runs[step];
            if (run == null) {
                AvelPlanStep.Clear clear = (AvelPlanStep.Clear) this.plan.steps().get(step);
                if (!clear.condition().test(this.state)) continue;
                openBlock();
                this.work.clear(step);
                continue;
            }
            if (!run.condition().test(this.state)) continue;
            if (!(run.node().work() instanceof AvelGraphWork.Flip)) {
                openBlock();
                if (!this.listener.beforeStep(step)) continue;
                this.work.run(step);
                this.listener.afterStep(step);
            }
            this.state.flip(run.flipsAfter());
        }
        if (this.isBlockOpen) {
            this.isBlockOpen = false;
            this.work.endFree();
        }
    }

    private void openBlock() {
        if (this.isBlockOpen) return;
        this.isBlockOpen = true;
        this.work.beginFree();
    }
}

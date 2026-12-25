package dev.elifian.avel.common.runtime.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanAccess;
import dev.elifian.avel.common.graph.AvelPlanState;
import dev.elifian.avel.common.graph.AvelPlanStep;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The host enters phases late, twice, backwards or never, and renders region scenes in the middle of a frame. Whatever
 * it does, each free step whose condition holds runs exactly once per frame in plan order, clears before skipped
 * segments still happen, and a step that doesn't run doesn't flip.
 */
class AvelFrameExecutorTest {
    private static final String CAMERA = "camera";
    private static final String OUTPUT = "output";
    private static final String DEPTH = "depth";
    private static final String FLAG = "fx";
    private static final AvelWorldPhase[] IN_ORDER = {AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.SKY, AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.HAND, AvelWorldPhase.DEFERRED, AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.PARTICLES, AvelWorldPhase.HAND_TRANSLUCENT, AvelWorldPhase.COMPOSITE, AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END};
    private static final AvelFramePlan PLAN = AvelGraphCompiler.compile(pipeline(), "minecraft:overworld");

    @Test
    void inOrderFrameRunsEveryFreeStepOnce() {
        Frame frame = new Frame(true);
        frame.enter(IN_ORDER);

        assertEquals(expectedSteps(true), frame.work.steps());
    }

    @Test
    void lateAnchorRunsTheFreeStepsBeforeItAndTheClearsOfSkippedSegments() {
        Frame frame = new Frame(true);
        frame.enter(AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.TERRAIN_TRANSLUCENT);

        assertEquals(stepsBefore(PLAN.segment(AvelGraphAnchor.TRANSLUCENT).first()), frame.work.steps());
        frame.enter(AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END);
        assertEquals(expectedSteps(true), frame.work.steps());
    }

    @Test
    void anchorsEnteredTwiceOrBackwardsRunNothing() {
        Frame frame = new Frame(true);
        frame.enter(AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.DEFERRED);
        List<String> afterDeferred = frame.work.steps();
        frame.enter(AvelWorldPhase.ENTITIES, AvelWorldPhase.SKY, AvelWorldPhase.HAND, AvelWorldPhase.DEFERRED);

        assertEquals(afterDeferred, frame.work.steps());
        frame.enter(AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.HAND, AvelWorldPhase.COMPOSITE, AvelWorldPhase.HAND_TRANSLUCENT, AvelWorldPhase.FINAL, AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END);
        assertEquals(expectedSteps(true), frame.work.steps());
    }

    @Test
    void anchorsNeverEnteredRunAtFinal() {
        Frame frame = new Frame(true);
        frame.enter(AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END);

        assertEquals(expectedSteps(true), frame.work.steps());
    }

    @Test
    void failedConditionSkipsTheStepAndItsFlip() {
        Frame skipped = new Frame(false);
        int before = skipped.current("pre");
        skipped.enter(IN_ORDER);

        assertEquals(expectedSteps(false), skipped.work.steps());
        assertEquals(before, skipped.current("pre"));
        Frame ran = new Frame(true);
        ran.enter(IN_ORDER);
        assertNotEquals(before, ran.current("pre"));
    }

    @Test
    void cancelledStepNeitherRunsNorFlips() {
        Frame frame = new Frame(true, new AvelFrameExecutor.Listener() {
            @Override
            public boolean beforeStep(int step) {
                return step != PLAN.stepOf("pre");
            }

            @Override
            public void afterStep(int step) {
            }
        });
        int before = frame.current("pre");
        frame.enter(IN_ORDER);

        assertEquals(expectedSteps(false), frame.work.steps());
        assertEquals(before, frame.current("pre"));
    }

    @Test
    void freeStepsRunInHostStateBlocksBetweenSegments() {
        Frame frame = new Frame(true);
        frame.enter(IN_ORDER);

        List<String> calls = frame.work.calls;
        assertEquals(calls.stream().filter("begin"::equals).count(), calls.stream().filter("end"::equals).count());
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i).startsWith("run:") || calls.get(i).startsWith("clear:")) assertEquals("begin", lastBlockMark(calls, i), calls.toString());
        }
    }

    @Test
    void segmentBarriersComeOncePerSegmentAndMemberBeforeBatches() {
        Frame frame = new Frame(true);
        frame.enter(AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.TERRAIN_OPAQUE);
        frame.work.calls.clear();
        int terrain = PLAN.stepOf("terrain");
        frame.executor.beforeBatch(terrain);
        frame.executor.beforeBatch(terrain);
        frame.executor.beforeBatch(PLAN.stepOf("entities"));

        assertEquals(List.of("segment:OPAQUE_TERRAIN", "member:terrain"), frame.work.calls);
        assertEquals(1, frame.executor.strayBatches());
        frame.enter(AvelWorldPhase.ENTITIES);
        frame.work.calls.clear();
        frame.executor.beforeBatch(PLAN.stepOf("entities"));
        frame.executor.beforeBatch(terrain);
        assertEquals(List.of("segment:OPAQUE_OBJECTS", "member:entities"), frame.work.calls);
        assertEquals(2, frame.executor.strayBatches());
    }

    @Test
    void phasesInsideRegionScenesAreIgnored() {
        Frame frame = new Frame(true);
        frame.enter(AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.TERRAIN_OPAQUE);
        List<String> beforeRegion = frame.work.steps();
        frame.executor.beginRegion();
        frame.enter(AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.DEFERRED, AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END);
        frame.executor.endRegion();

        assertEquals(beforeRegion, frame.work.steps());
        assertEquals(AvelGraphAnchor.OPAQUE_TERRAIN, frame.executor.openAnchor());
        frame.enter(AvelWorldPhase.ENTITIES, AvelWorldPhase.HAND, AvelWorldPhase.DEFERRED, AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.HAND_TRANSLUCENT, AvelWorldPhase.COMPOSITE, AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END);
        assertEquals(expectedSteps(true), frame.work.steps());
    }

    /** Free steps, outside every segment, in plan order; pre runs only when its flag holds. */
    private static List<String> expectedSteps(boolean isFlagSet) {
        List<String> steps = new ArrayList<>(stepsBefore(PLAN.steps().size()));
        if (!isFlagSet) steps.remove("run:pre");
        return steps;
    }

    private static List<String> stepsBefore(int end) {
        List<String> steps = new ArrayList<>();
        for (int step = 0; step < end; step++) {
            if (isMember(step)) continue;
            AvelPlanStep planStep = PLAN.steps().get(step);
            if (planStep instanceof AvelPlanStep.Run run && !(run.node().work() instanceof AvelGraphWork.Flip)) steps.add("run:" + run.node().id());
            if (planStep instanceof AvelPlanStep.Clear clear) steps.add(clearName(clear));
        }
        return steps;
    }

    private static boolean isMember(int step) {
        for (AvelGraphAnchor anchor : AvelGraphAnchor.values()) {
            if (PLAN.segment(anchor).contains(step)) return true;
        }
        return false;
    }

    private static String clearName(AvelPlanStep.Clear clear) {
        List<String> resources = new ArrayList<>();
        for (int resource : clear.resources()) resources.add(PLAN.resources().get(resource).id());
        return "clear:" + String.join(",", resources);
    }

    private static String lastBlockMark(List<String> calls, int before) {
        for (int i = before - 1; i >= 0; i--) {
            if (calls.get(i).equals("begin") || calls.get(i).equals("end")) return calls.get(i);
        }
        return "none";
    }

    /**
     * pre is a flagged pass that flips its pair; the scene members of four segments draw into a cleared buffer that
     * deferred reads, and final reads what the translucent segment drew.
     */
    private static AvelGraphPipeline pipeline() {
        List<AvelGraphResource> resources = List.of(
                AvelGraphResource.Texture.of(OUTPUT, "RGBA8", AvelGraphSize.SCREEN).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP),
                AvelGraphResource.Texture.of(DEPTH, "DEPTH24", AvelGraphSize.RENDER).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP),
                AvelGraphResource.Texture.of("gbuf", "RGBA16F", AvelGraphSize.RENDER).withClear(AvelGraphClear.TRANSPARENT),
                AvelGraphResource.Texture.of("pre", "RGBA16F", AvelGraphSize.RENDER).withClear(AvelGraphClear.KEEP),
                AvelGraphResource.Texture.of("trans", "RGBA16F", AvelGraphSize.RENDER).withClear(AvelGraphClear.TRANSPARENT));
        List<AvelGraphNode> nodes = List.of(
                classic(screen("pre", List.of("pre"), "pre"), List.of("pre")).withCondition(new AvelGraphCondition.Flag(FLAG)),
                classic(scene("terrain", AvelGraphGeometry.TERRAIN_SOLID, AvelGraphAccess.color("gbuf"), AvelGraphAccess.depth(DEPTH)), List.of()),
                classic(scene("entities", AvelGraphGeometry.ENTITIES, AvelGraphAccess.color("gbuf"), AvelGraphAccess.depth(DEPTH)), List.of()),
                classic(scene("hand", AvelGraphGeometry.HAND_SOLID, AvelGraphAccess.color("gbuf"), AvelGraphAccess.depth(DEPTH)), List.of()),
                classic(screen("deferred", List.of("gbuf", "pre"), OUTPUT), List.of()),
                classic(scene("water", AvelGraphGeometry.TERRAIN_TRANSLUCENT, AvelGraphAccess.color("trans"), AvelGraphAccess.depth(DEPTH)), List.of()),
                classic(screen("final", List.of("pre", "trans"), OUTPUT), List.of()));
        return new AvelGraphPipeline(List.of(new AvelGraphView.Camera(CAMERA)), resources, nodes, List.of());
    }

    private static AvelGraphNode screen(String id, List<String> samples, String... draws) {
        List<AvelGraphAccess> accesses = new ArrayList<>();
        for (String sample : samples) accesses.add(AvelGraphAccess.sampled(sample));
        for (String draw : draws) accesses.add(AvelGraphAccess.color(draw));
        return new AvelGraphNode(id, AvelGraphWork.Fullscreen.of(AvelGraphShader.of(id + ".fsh")), accesses, AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
    }

    private static AvelGraphNode scene(String id, AvelGraphGeometry geometry, AvelGraphAccess... accesses) {
        return AvelGraphNode.of(id, AvelGraphWork.SceneDraw.of(CAMERA, AvelGraphShader.of(id + ".glsl"), geometry), accesses);
    }

    private static AvelGraphNode classic(AvelGraphNode node, List<String> flipsAfter) {
        return node.withPin(new AvelGraphPin.Classic(flipsAfter, !flipsAfter.isEmpty()));
    }

    private static final class Frame {
        final AvelPlanState state = PLAN.newState();
        final RecordingWork work = new RecordingWork();
        final AvelFrameExecutor executor;

        Frame(boolean isFlagSet) {
            this(isFlagSet, AvelFrameExecutor.Listener.NONE);
        }

        Frame(boolean isFlagSet, AvelFrameExecutor.Listener listener) {
            this.state.setFlag(PLAN.flagIndex(FLAG), isFlagSet);
            this.executor = new AvelFrameExecutor(PLAN, this.state, this.work, listener);
        }

        void enter(AvelWorldPhase... phases) {
            for (AvelWorldPhase phase : phases) this.executor.enterPhase(phase);
        }

        int current(String resource) {
            return this.state.texture(PLAN.resourceIndex(resource), AvelPlanAccess.Side.CURRENT, 0);
        }
    }

    private static final class RecordingWork implements AvelPlanWork {
        final List<String> calls = new ArrayList<>();

        List<String> steps() {
            return this.calls.stream().filter(call -> call.startsWith("run:") || call.startsWith("clear:")).toList();
        }

        @Override
        public void beginFree() {
            this.calls.add("begin");
        }

        @Override
        public void endFree() {
            this.calls.add("end");
        }

        @Override
        public void run(int step) {
            this.calls.add("run:" + ((AvelPlanStep.Run) PLAN.steps().get(step)).node().id());
        }

        @Override
        public void clear(int step) {
            this.calls.add(clearName((AvelPlanStep.Clear) PLAN.steps().get(step)));
        }

        @Override
        public void segmentBarriers(AvelGraphAnchor anchor) {
            this.calls.add("segment:" + anchor);
        }

        @Override
        public void memberBarriers(int step) {
            this.calls.add("member:" + ((AvelPlanStep.Run) PLAN.steps().get(step)).node().id());
        }
    }
}

package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.DEPTH;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.color;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.hostDepth;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.pipeline;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.run;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.scene;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The host issues each camera scene draw as zero, one or many batches and may interleave the draws of one segment.
 * Executing the plan with batches as omitted or repeated executions of the member steps, every read after the segment
 * must see the clear followed by exactly the batches that drew into the resource, in issue order.
 */
class AvelGraphSceneBatchesTest {
    private static final AvelGraphPipeline OPAQUE = pipeline(
            List.of(output(), hostDepth(), color("normalTex").withClear(AvelGraphClear.TRANSPARENT)),
            scene("blocks", List.of(AvelGraphGeometry.BLOCK_ENTITIES), AvelGraphAccess.color("normalTex"), AvelGraphAccess.depth(DEPTH)),
            scene("entities", List.of(AvelGraphGeometry.ENTITIES), AvelGraphAccess.color("normalTex"), AvelGraphAccess.depth(DEPTH)),
            screen("lighting", List.of("normalTex"), OUTPUT));

    @Test
    void segmentKeepsContentsForAnyBatchCount() {
        List<List<String>> frames = List.of(List.of(), List.of("blocks"), List.of("blocks", "blocks", "entities", "blocks"), List.of("entities"), List.of());
        AvelFramePlan plan = compile(OPAQUE);
        AvelPlanState state = plan.newState();
        String[] physical = new String[plan.textures().size()];
        Arrays.fill(physical, "init");
        for (List<String> batches : frames) {
            List<String> expected = new ArrayList<>(List.of("clear"));
            expected.addAll(batches);

            assertEquals(List.of("lighting:normalTex=" + String.join(",", expected)), drawFrame(plan, state, physical, batches), batches.toString());
        }
    }

    @Test
    void segmentMembersNeverShareTextures() {
        AvelGraphPipeline pipeline = pipeline(
                List.of(output(), hostDepth(), color("scratch").withClear(AvelGraphClear.DONT_CARE), color("normalTex").withClear(AvelGraphClear.DONT_CARE)),
                scene("blocks", List.of(AvelGraphGeometry.BLOCK_ENTITIES), AvelGraphAccess.color("scratch"), AvelGraphAccess.depth(DEPTH)),
                scene("entities", List.of(AvelGraphGeometry.ENTITIES), AvelGraphAccess.color("normalTex"), AvelGraphAccess.depth(DEPTH)),
                screen("lighting", List.of("normalTex"), OUTPUT));
        AvelFramePlan plan = compile(pipeline);
        String[] physical = new String[plan.textures().size()];
        Arrays.fill(physical, "init");

        List<Integer> scratch = plan.resources().get(plan.resourceIndex("scratch")).textures();
        assertEquals(List.of(), scratch.stream().filter(plan.resources().get(plan.resourceIndex("normalTex")).textures()::contains).toList());
        String read = drawFrame(plan, plan.newState(), physical, List.of("entities", "blocks", "entities")).get(0);
        assertFalse(read.contains("blocks"), read);
    }

    /** Runs one frame, with the opaque segment drawn as batches, and returns what each sampled read saw. */
    private static List<String> drawFrame(AvelFramePlan plan, AvelPlanState state, String[] physical, List<String> batches) {
        List<String> reads = new ArrayList<>();
        AvelPlanSegment opaque = plan.segment(AvelGraphAnchor.OPAQUE_OBJECTS);
        for (int step = 0; step < plan.steps().size(); step++) {
            if (step == opaque.first()) {
                for (String member : batches) drawBatch(state, physical, run(plan, member));
                step = opaque.end() - 1;
                continue;
            }
            if (plan.steps().get(step) instanceof AvelPlanStep.Clear clear) {
                for (int resource : clear.resources()) physical[state.texture(resource, AvelPlanAccess.Side.CURRENT, 0)] = "clear";
                continue;
            }
            AvelPlanStep.Run run = (AvelPlanStep.Run) plan.steps().get(step);
            for (AvelPlanAccess access : run.accesses()) {
                if (access.usage() == AvelGraphUsage.SAMPLED) reads.add(run.node().id() + ":" + plan.resources().get(access.resource()).id() + "=" + physical[state.texture(access)]);
            }
            drawBatch(state, physical, run);
            state.flip(run.flipsAfter());
        }
        state.endFrame();
        return reads;
    }

    /** Applies the load and store actions of every attachment around one batch of the node. */
    private static void drawBatch(AvelPlanState state, String[] physical, AvelPlanStep.Run run) {
        for (AvelPlanAttachment attachment : run.attachments()) {
            int texture = state.texture(attachment.access());
            if (texture == AvelPlanState.HOST_TEXTURE) continue;
            String loaded = switch (attachment.load()) {
                case LOAD -> physical[texture];
                case CLEAR -> "clear";
                case DONT_CARE -> "undefined";
            };
            physical[texture] = attachment.store() == AvelPlanAttachment.Store.STORE ? loaded + "," + run.node().id() : "discarded";
        }
    }
}

package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.CAMERA;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.OVERWORLD;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.color;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.order;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.pipeline;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Pinned nodes must reproduce the classic buffer flips: a full-screen pass writes the alternate texture and flips its
 * draw buffers afterwards unless told not to, scene passes write in place, group pre-flips, as flip nodes, run even
 * when the pass after them doesn't, and a flipped buffer carries its latest contents into the next frame. Each read is
 * compared by the write that produced its contents, against a direct simulation of that model.
 */
class AvelGraphClassicFlipsTest {
    private static final List<String> BUFFERS = List.of("c0", "c1", "c2", "c3", "c4");
    private static final AvelGraphPipeline PIPELINE = pipeline(
            List.of(output(), color("c0"), color("c1"), color("c2"), color("c3"), color("c4").withClear(AvelGraphClear.KEEP)),
            classic(AvelGraphNode.of("gbuffers", AvelGraphWork.SceneDraw.of(CAMERA, AvelGraphShader.of("gbuffers.glsl"), AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.color("c0"), AvelGraphAccess.color("c1")), List.of(), false),
            classic(screen("deferred", List.of("c0"), "c0", "c2"), List.of("c0", "c2"), true),
            classic(screen("composite", List.of("c1"), "c3", "c1"), List.of("c3"), true),
            flip("group1", "c1"),
            classic(screen("composite1", List.of("c0", "c1", "c3"), "c0"), List.of(), true),
            classic(screen("composite2", List.of("c0"), "c2"), List.of("c2"), true),
            flip("group3", "c3"),
            classic(screen("composite3", List.of("c2"), "c2"), List.of("c2", "c3"), true).withCondition(new AvelGraphCondition.Flag("fx")),
            classic(screen("composite4", List.of("c4"), "c4"), List.of("c4"), true),
            classic(screen("final", List.of("c0", "c1", "c2", "c3", "c4"), OUTPUT), List.of(), false));

    private static AvelGraphNode screen(String id, List<String> samples, String... draws) {
        return AvelGraphFixtures.screen(id, samples, draws);
    }

    private static AvelGraphNode classic(AvelGraphNode node, List<String> flipsAfter, boolean writesAlternate) {
        return node.withPin(new AvelGraphPin.Classic(flipsAfter, writesAlternate));
    }

    private static AvelGraphNode flip(String id, String... buffers) {
        return classic(AvelGraphNode.of(id, AvelGraphWork.FLIP), List.of(buffers), false);
    }

    private static boolean runs(AvelGraphNode node, int frame) {
        return !(node.condition() instanceof AvelGraphCondition.Flag) || frame % 2 == 0;
    }

    @Test
    void pinnedNodesKeepDeclaredOrder() {
        assertEquals(List.of("gbuffers", "deferred", "composite", "group1", "composite1", "composite2", "group3", "composite3", "composite4", "final"), order(compile(PIPELINE)));
    }

    @Test
    void readsMatchClassicFlips() {
        assertEquals(classicReads(PIPELINE, 4), planReads(PIPELINE, 4));
    }

    @Test
    void groupFlipSurvivesEditsOfItsFirstPass() {
        AvelGraphNode replacement = classic(screen("composite1", List.of("c1"), "c0"), List.of("c0"), true);
        List<AvelGraphOperation> operations = List.of(new AvelGraphOperation.Disable("composite1"), new AvelGraphOperation.Remove("composite1"), new AvelGraphOperation.Replace(replacement));
        for (AvelGraphOperation operation : operations) {
            AvelGraphEditResult result = AvelGraphEditor.apply(PIPELINE, List.of(new AvelGraphEdit("mod", 0, operation)), OVERWORLD);

            assertEquals(List.of(), result.problems(), operation.toString());
            assertTrue(order(compile(result.pipeline())).contains("group1"), operation.toString());
            assertEquals(classicReads(result.pipeline(), 4), planReads(result.pipeline(), 4), operation.toString());
        }
    }

    /** The classic model: per buffer a main and an alternate texture, flips reset at frame start after copying back. */
    private static List<String> classicReads(AvelGraphPipeline pipeline, int frames) {
        Map<String, String[]> textures = new HashMap<>();
        for (String buffer : BUFFERS) textures.put(buffer, new String[] {"init", "init"});
        Map<String, Boolean> flipped = new HashMap<>();
        List<String> reads = new ArrayList<>();
        for (int frame = 0; frame < frames; frame++) {
            for (String buffer : BUFFERS) flipped.put(buffer, false);
            for (String buffer : BUFFERS) {
                if (!pipeline.resource(buffer).clear().equals(AvelGraphClear.KEEP)) textures.get(buffer)[0] = "clear@" + frame;
            }
            for (AvelGraphNode node : pipeline.nodes()) {
                AvelGraphPin.Classic pin = (AvelGraphPin.Classic) node.pin();
                if (!node.isEnabled() || !runs(node, frame)) continue;
                for (AvelGraphAccess access : node.accesses()) {
                    if (access.usage() != AvelGraphUsage.SAMPLED) continue;
                    reads.add(node.id() + ":" + access.resource() + "=" + textures.get(access.resource())[flipped.get(access.resource()) ? 1 : 0]);
                }
                for (AvelGraphAccess access : node.accesses()) {
                    if (access.usage() != AvelGraphUsage.COLOR_ATTACHMENT || access.resource().equals(OUTPUT)) continue;
                    boolean isAlternate = flipped.get(access.resource()) != pin.writesAlternate();
                    textures.get(access.resource())[isAlternate ? 1 : 0] = node.id() + "@" + frame;
                }
                for (String buffer : pin.flipsAfter()) flipped.put(buffer, !flipped.get(buffer));
            }
            for (String buffer : BUFFERS) {
                String[] pair = textures.get(buffer);
                if (flipped.get(buffer)) pair[0] = pair[1];
            }
        }
        return reads;
    }

    private static List<String> planReads(AvelGraphPipeline pipeline, int frames) {
        AvelFramePlan plan = compile(pipeline);
        AvelPlanState state = plan.newState();
        String[] physical = new String[plan.textures().size()];
        Arrays.fill(physical, "init");
        List<String> reads = new ArrayList<>();
        for (int frame = 0; frame < frames; frame++) {
            state.setFlag(plan.flagIndex("fx"), frame % 2 == 0);
            for (AvelPlanStep step : plan.steps()) {
                if (step instanceof AvelPlanStep.Clear clear) {
                    for (int resource : clear.resources()) physical[state.texture(resource, AvelPlanAccess.Side.CURRENT, 0)] = "clear@" + frame;
                    continue;
                }
                AvelPlanStep.Run run = (AvelPlanStep.Run) step;
                if (!run.condition().test(state)) continue;
                for (AvelPlanAccess access : run.accesses()) {
                    if (access.usage() == AvelGraphUsage.SAMPLED) reads.add(run.node().id() + ":" + plan.resources().get(access.resource()).id() + "=" + physical[state.texture(access)]);
                }
                for (AvelPlanAccess access : run.accesses()) {
                    int texture = state.texture(access);
                    if (access.usage().writes() && texture != AvelPlanState.HOST_TEXTURE) physical[texture] = run.node().id() + "@" + frame;
                }
                state.flip(run.flipsAfter());
            }
            state.endFrame();
        }
        return reads;
    }
}

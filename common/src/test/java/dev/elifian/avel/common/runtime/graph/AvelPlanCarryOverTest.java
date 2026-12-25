package dev.elifian.avel.common.runtime.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphCondition;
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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class AvelPlanCarryOverTest {
    private static final AvelGraphSize FIXED = new AvelGraphSize.Fixed(4, 4, 1);
    private static final AvelGraphPin KEPT = new AvelGraphPin.Classic(List.of(), false);
    private static final AvelPlanAccess.Side CURRENT = AvelPlanAccess.Side.CURRENT;
    private static final AvelPlanAccess.Side NEXT = AvelPlanAccess.Side.NEXT;

    @Test
    void pairSideAndHistoryPositionCarryOverIntoAPlanWithMoreResources() {
        AvelFramePlan before = plan("RGBA16F", false);
        AvelFramePlan after = plan("RGBA16F", true);
        AvelPlanState oldState = runFrames(before, 3);
        AvelPlanCarryOver carryOver = AvelPlanCarryOver.between(before, after);
        AvelPlanState newState = after.newState();
        newState.continueFrom(oldState, carryOver.previousResources());
        int[] previousTextures = carryOver.previousTextures();
        int pair = after.resourceIndex("acc");
        int oldPair = before.resourceIndex("acc");
        assertEquals(oldState.texture(oldPair, CURRENT, 0), previousTextures[newState.texture(pair, CURRENT, 0)], "read side of the pair");
        assertEquals(oldState.texture(oldPair, NEXT, 0), previousTextures[newState.texture(pair, NEXT, 0)], "write side of the pair");
        int history = after.resourceIndex("hist");
        int oldHistory = before.resourceIndex("hist");
        for (int age = 0; age <= 1; age++) assertEquals(oldState.texture(oldHistory, CURRENT, age), previousTextures[newState.texture(history, CURRENT, age)], "history slot of age " + age);
        assertEquals(-1, carryOver.previousResources()[after.resourceIndex("fresh")], "a resource the old plan lacks");
    }

    @Test
    void historyWhoseFormatChangesStartsFreshWhileThePairCarriesOver() {
        AvelFramePlan before = plan("RGBA16F", false);
        AvelFramePlan after = plan("RGBA8", false);
        AvelPlanCarryOver carryOver = AvelPlanCarryOver.between(before, after);
        int history = after.resourceIndex("hist");
        assertEquals(-1, carryOver.previousResources()[history]);
        for (int texture : after.resources().get(history).textures()) assertEquals(-1, carryOver.previousTextures()[texture]);
        assertEquals(before.resourceIndex("acc"), carryOver.previousResources()[after.resourceIndex("acc")]);
    }

    /** Runs frames of a plan the way the walk does: the pair flips once per frame and history rings rotate. */
    private static AvelPlanState runFrames(AvelFramePlan plan, int frames) {
        AvelPlanState state = plan.newState();
        for (int frame = 0; frame < frames; frame++) {
            state.flip(List.of(plan.resourceIndex("acc")));
            state.endFrame();
        }
        return state;
    }

    /** A pair that accumulates and a history ring of historyFormat; withFresh puts a new resource first, moving every index. */
    private static AvelFramePlan plan(String historyFormat, boolean withFresh) {
        List<AvelGraphResource> resources = new ArrayList<>();
        List<AvelGraphNode> nodes = new ArrayList<>();
        if (withFresh) {
            resources.add(texture("fresh", "RGBA16F"));
            nodes.add(screen("fresh", AvelGraphAccess.color("fresh")));
        }
        resources.add(texture("acc", "RGBA16F"));
        resources.add(texture("hist", historyFormat).withHistory(1));
        nodes.add(screen("accumulate", AvelGraphAccess.sampled("acc"), AvelGraphAccess.color("acc")).withPin(new AvelGraphPin.Classic(List.of("acc"), true)));
        nodes.add(screen("history", AvelGraphAccess.previous("hist", 1), AvelGraphAccess.color("hist")));
        AvelGraphPipeline pipeline = new AvelGraphPipeline(List.of(new AvelGraphView.Camera("camera")), resources, nodes, List.of());
        return AvelGraphCompiler.compile(pipeline, "minecraft:overworld");
    }

    private static AvelGraphResource.Texture texture(String id, String format) {
        return AvelGraphResource.Texture.of(id, format, FIXED).withClear(AvelGraphClear.KEEP);
    }

    private static AvelGraphNode screen(String id, AvelGraphAccess... accesses) {
        return new AvelGraphNode(id, AvelGraphWork.Fullscreen.of(AvelGraphShader.of(id)), List.of(accesses), AvelGraphCondition.ALWAYS, KEPT, true);
    }
}

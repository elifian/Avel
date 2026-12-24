package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.color;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.pipeline;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class AvelPlanDiffTest {
    private static final AvelGraphPipeline BASE = pipeline(
            List.of(output(), color("scene"), color("glow")),
            List.of(AvelGraphParameter.of("EXPOSURE", AvelGraphParameter.Type.FLOAT, 0.0, 4.0, 1.0, true)),
            screen("scene", List.of(), "scene"),
            screen("glow", List.of("scene"), "glow"),
            screen("final", List.of("scene", "glow"), OUTPUT));

    /** Options each program reads, as a pack loader learns them from the reflection of the linked program. */
    private static final Map<String, List<String>> PROGRAM_OPTIONS = Map.of("scene.fsh", List.of("WAVES"), "glow.fsh", List.of(), "final.fsh", List.of("TONEMAP", "WAVES"));

    /** Loads BASE the way a pack loader would, keying each node's variant by the values of the options its program reads. */
    private static AvelGraphPipeline load(Map<String, String> options) {
        List<AvelGraphNode> nodes = new ArrayList<>();
        for (AvelGraphNode node : BASE.nodes()) {
            String program = node.id() + ".fsh";
            String variant = PROGRAM_OPTIONS.get(program).stream().map(option -> option + "=" + options.get(option)).collect(Collectors.joining(";"));
            nodes.add(node.withWork(AvelGraphWork.Fullscreen.of(new AvelGraphShader(program, variant))));
        }
        return BASE.withNodes(nodes);
    }

    private static Map<String, String> with(Map<String, String> options, String option, String value) {
        Map<String, String> changed = new HashMap<>(options);
        changed.put(option, value);
        return changed;
    }

    private static AvelGraphPipeline withNodes(AvelGraphNode... replacements) {
        List<AvelGraphNode> nodes = new ArrayList<>(BASE.nodes());
        for (AvelGraphNode node : replacements) nodes.set(BASE.nodeIndex(node.id()), node);
        return BASE.withNodes(nodes);
    }

    @Test
    void recompiledPlanHasNoDiff() {
        assertTrue(AvelPlanDiff.between(compile(BASE), compile(BASE)).isEmpty());
    }

    @Test
    void liveParameterValueIgnored() {
        AvelGraphPipeline brighter = BASE.withParameters(List.of(BASE.parameter("EXPOSURE").withValue(2.0)));

        assertTrue(AvelPlanDiff.between(compile(BASE), compile(brighter)).isEmpty());
    }

    @Test
    void shaderChangeTouchesOnlyNode() {
        AvelGraphNode glow = BASE.node("glow").withWork(AvelGraphWork.Fullscreen.of(AvelGraphShader.of("glow2.fsh")));

        AvelPlanDiff diff = AvelPlanDiff.between(compile(BASE), compile(withNodes(glow)));

        assertEquals(Set.of("glow"), diff.nodes());
        assertTrue(diff.resources().isEmpty());
        assertFalse(diff.isAllocationChanged());
        assertFalse(diff.isScheduleChanged());
    }

    @Test
    void optionChangeTouchesOnlyNodesWhoseProgramReadsIt() {
        Map<String, String> options = Map.of("WAVES", "true", "TONEMAP", "aces", "DEBUG_VIEW", "0");
        AvelFramePlan base = compile(load(options));

        AvelPlanDiff tonemap = AvelPlanDiff.between(base, compile(load(with(options, "TONEMAP", "filmic"))));
        AvelPlanDiff unused = AvelPlanDiff.between(base, compile(load(with(options, "DEBUG_VIEW", "1"))));

        assertEquals(Set.of("final"), tonemap.nodes());
        assertFalse(tonemap.isScheduleChanged());
        assertTrue(unused.isEmpty());
    }

    @Test
    void formatChangeReallocates() {
        AvelGraphPipeline changed = BASE.withResources(List.of(output(), color("scene"), color("glow").withFormat("RGBA8")));

        AvelPlanDiff diff = AvelPlanDiff.between(compile(BASE), compile(changed));

        assertEquals(Set.of("glow"), diff.resources());
        assertTrue(diff.isAllocationChanged());
        assertTrue(diff.nodes().isEmpty());
    }

    @Test
    void disabledNodeRemovedAndScheduleChanged() {
        AvelGraphNode glow = BASE.node("glow").withEnabled(false);
        AvelGraphNode output = screen("final", List.of("scene"), OUTPUT);

        AvelPlanDiff diff = AvelPlanDiff.between(compile(BASE), compile(withNodes(glow, output)));

        assertEquals(Set.of("glow"), diff.removedNodes());
        assertEquals(Set.of("final"), diff.nodes());
        assertEquals(Set.of("glow"), diff.resources());
        assertTrue(diff.isScheduleChanged());
    }
}

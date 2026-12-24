package dev.elifian.avel.common.graph;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

final class AvelGraphFixtures {
    static final String CAMERA = "camera";
    static final String SUN = "sun";
    static final String OUTPUT = "output";
    static final String DEPTH = "depth";
    static final String OVERWORLD = "minecraft:overworld";

    private AvelGraphFixtures() {
    }

    static AvelGraphResource.Texture color(String id) {
        return AvelGraphResource.Texture.of(id, "RGBA16F", AvelGraphSize.RENDER);
    }

    static AvelGraphResource.Texture output() {
        return AvelGraphResource.Texture.of(OUTPUT, "RGBA8", AvelGraphSize.SCREEN).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP);
    }

    static AvelGraphResource.Texture hostDepth() {
        return AvelGraphResource.Texture.of(DEPTH, "DEPTH24", AvelGraphSize.RENDER).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP);
    }

    static AvelGraphPipeline pipeline(List<AvelGraphResource> resources, List<AvelGraphParameter> parameters, AvelGraphNode... nodes) {
        List<AvelGraphView> views = List.of(new AvelGraphView.Camera(CAMERA), new AvelGraphView.Shadow(SUN, 1));
        return new AvelGraphPipeline(views, resources, List.of(nodes), parameters);
    }

    static AvelGraphPipeline pipeline(List<AvelGraphResource> resources, AvelGraphNode... nodes) {
        return pipeline(resources, List.of(), nodes);
    }

    /** Fullscreen node sampling samples and drawing to draws. */
    static AvelGraphNode screen(String id, List<String> samples, String... draws) {
        List<AvelGraphAccess> accesses = new ArrayList<>();
        for (String sample : samples) accesses.add(AvelGraphAccess.sampled(sample));
        for (String draw : draws) accesses.add(AvelGraphAccess.color(draw));
        return new AvelGraphNode(id, AvelGraphWork.Fullscreen.of(AvelGraphShader.of(id + ".fsh")), accesses, AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
    }

    /** Camera-view scene draw of geometry with the given accesses. */
    static AvelGraphNode scene(String id, List<AvelGraphGeometry> geometry, AvelGraphAccess... accesses) {
        AvelGraphWork.SceneDraw draw = AvelGraphWork.SceneDraw.of(CAMERA, AvelGraphShader.of(id + ".glsl"), geometry.toArray(new AvelGraphGeometry[0]));
        return AvelGraphNode.of(id, draw, accesses);
    }

    static AvelFramePlan compile(AvelGraphPipeline pipeline) {
        return AvelGraphCompiler.compile(pipeline, OVERWORLD);
    }

    static List<AvelGraphProblem> problems(AvelGraphPipeline pipeline) {
        return assertThrows(AvelGraphException.class, () -> compile(pipeline)).problems();
    }

    static List<String> order(AvelFramePlan plan) {
        List<String> order = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run) order.add(run.node().id());
        }
        return order;
    }

    static AvelPlanStep.Run run(AvelFramePlan plan, String node) {
        return (AvelPlanStep.Run) plan.steps().get(plan.stepOf(node));
    }

    static AvelPlanAccess access(AvelFramePlan plan, String node, String resource, AvelGraphUsage usage) {
        int index = plan.resourceIndex(resource);
        for (AvelPlanAccess access : run(plan, node).accesses()) {
            if (access.resource() == index && access.usage() == usage) return access;
        }
        throw new AssertionError(node + " has no " + usage + " access to " + resource);
    }

    static AvelPlanAttachment attachment(AvelFramePlan plan, String node, String resource) {
        int index = plan.resourceIndex(resource);
        for (AvelPlanAttachment attachment : run(plan, node).attachments()) {
            if (attachment.access().resource() == index) return attachment;
        }
        throw new AssertionError(node + " has no attachment " + resource);
    }

    /** Barrier of the node's step on resource for usage, or null. */
    static AvelPlanBarrier barrier(AvelFramePlan plan, String node, String resource, AvelGraphUsage usage) {
        return find(run(plan, node).barriers(), plan.resourceIndex(resource), usage);
    }

    static AvelPlanBarrier segmentBarrier(AvelFramePlan plan, AvelGraphAnchor anchor, String resource, AvelGraphUsage usage) {
        return find(plan.segment(anchor).barriers(), plan.resourceIndex(resource), usage);
    }

    private static AvelPlanBarrier find(List<AvelPlanBarrier> barriers, int resource, AvelGraphUsage usage) {
        for (AvelPlanBarrier barrier : barriers) {
            if (barrier.access().resource() == resource && barrier.access().usage() == usage) return barrier;
        }
        return null;
    }

    /** First and end step of a segment. */
    static List<Integer> span(AvelPlanSegment segment) {
        return List.of(segment.first(), segment.end());
    }

    static List<AvelPlanStep.Clear> clears(AvelFramePlan plan) {
        List<AvelPlanStep.Clear> clears = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Clear clear) clears.add(clear);
        }
        return clears;
    }
}

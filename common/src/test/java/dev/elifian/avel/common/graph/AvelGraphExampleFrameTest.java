package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.CAMERA;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.DEPTH;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.SUN;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.access;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.attachment;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.barrier;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.hostDepth;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.order;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Frame of the AvelSL example pack: shadow, compute clouds, deferred lighting, water, history reflections, bloom. */
class AvelGraphExampleFrameTest {
    private static final AvelGraphPipeline FRAME = frame();

    private static AvelGraphPipeline frame() {
        List<AvelGraphResource> resources = List.of(
                output(),
                hostDepth(),
                AvelGraphResource.Texture.of("shadowDepth", "DEPTH32F", new AvelGraphSize.ShadowMap(SUN)).withClear(new AvelGraphClear.Depth(1.0f)),
                AvelGraphResource.Texture.of("cloudMap", "R8", new AvelGraphSize.Fixed(512, 512, 1)).withClear(AvelGraphClear.KEEP),
                texture("sceneTex", "RGBA16F").withMipLevels(0).withClear(AvelGraphClear.FOG),
                texture("normalTex", "RGBA16"),
                texture("surfaceTex", "RGBA8"),
                texture("waterTex", "RGBA16F"),
                texture("raysTex", "RGBA16F").withClear(AvelGraphClear.DONT_CARE),
                texture("historyTex", "RGBA16F").withHistory(1).withClear(AvelGraphClear.KEEP),
                AvelGraphResource.Texture.of("solidDepth", "DEPTH24", AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE),
                texture("debugTex", "RGBA8"));
        List<AvelGraphParameter> parameters = List.of(
                AvelGraphParameter.toggle("SHADOWS", true, false),
                AvelGraphParameter.toggle("CLOUDS", true, false),
                AvelGraphParameter.toggle("REFLECTIONS", true, true),
                AvelGraphParameter.toggle("GODRAYS", true, false),
                AvelGraphParameter.toggle("BLOOM", true, false),
                AvelGraphParameter.of("EXPOSURE", AvelGraphParameter.Type.FLOAT, 0.0, 4.0, 1.0, true));
        AvelGraphNode shadow = AvelGraphNode.of("shadow", AvelGraphWork.SceneDraw.of(SUN, AvelGraphShader.of("shadow.avsl"), AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT, AvelGraphGeometry.ENTITIES), AvelGraphAccess.depth("shadowDepth"))
                .withCondition(new AvelGraphCondition.All(List.of(new AvelGraphCondition.Parameter("SHADOWS"), new AvelGraphCondition.Flag("shadow_frame"))));
        AvelGraphNode clouds = AvelGraphNode.of("clouds", new AvelGraphWork.Compute(AvelGraphShader.of("clouds.avsl"), new AvelGraphDispatch.Groups(64, 64, 1)), AvelGraphAccess.of("cloudMap", AvelGraphUsage.STORAGE_WRITE))
                .withCondition(new AvelGraphCondition.Parameter("CLOUDS"));
        AvelGraphNode sky = cameraDraw("sky", AvelGraphRaster.SCENE, List.of(AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL), AvelGraphAccess.sampled("cloudMap"), AvelGraphAccess.color("sceneTex"), AvelGraphAccess.depth(DEPTH));
        AvelGraphNode terrain = cameraDraw("terrain", AvelGraphRaster.SCENE, List.of(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT), AvelGraphAccess.sampled("shadowDepth"), AvelGraphAccess.color("sceneTex"), AvelGraphAccess.color("normalTex"), AvelGraphAccess.color("surfaceTex"), AvelGraphAccess.depth(DEPTH));
        AvelGraphNode entities = cameraDraw("entities", AvelGraphRaster.SCENE, List.of(AvelGraphGeometry.ENTITIES, AvelGraphGeometry.BLOCK_ENTITIES), AvelGraphAccess.color("sceneTex"), AvelGraphAccess.color("normalTex"), AvelGraphAccess.color("surfaceTex"), AvelGraphAccess.depth(DEPTH));
        AvelGraphNode copyDepth = AvelGraphNode.of("copyDepth", AvelGraphWork.COPY, AvelGraphAccess.of(DEPTH, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of("solidDepth", AvelGraphUsage.COPY_TARGET));
        AvelGraphNode lighting = screen("lighting", List.of("sceneTex", "normalTex", "surfaceTex", "shadowDepth", DEPTH), "sceneTex");
        AvelGraphRaster blended = AvelGraphRaster.SCENE.withBlend(AvelGraphBlend.ALPHA);
        AvelGraphNode water = cameraDraw("water", new AvelGraphRaster(AvelGraphBlend.OFF, Map.of("sceneTex", AvelGraphBlend.ALPHA), new AvelGraphDepthTest(AvelGraphDepthTest.Compare.LESS_EQUAL, true)), List.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT), AvelGraphAccess.sampled("solidDepth"), AvelGraphAccess.sampled("shadowDepth"), AvelGraphAccess.color("sceneTex"), AvelGraphAccess.color("normalTex"), AvelGraphAccess.color("surfaceTex"), AvelGraphAccess.color("waterTex"), AvelGraphAccess.depth(DEPTH));
        AvelGraphNode weather = cameraDraw("weather", blended.withDepthTest(AvelGraphDepthTest.TEST_ONLY), List.of(AvelGraphGeometry.WEATHER), AvelGraphAccess.color("sceneTex"), AvelGraphAccess.of(DEPTH, AvelGraphUsage.DEPTH_READ));
        AvelGraphNode reflections = new AvelGraphNode("reflections", AvelGraphWork.Fullscreen.of(AvelGraphShader.of("reflections.avsl")), List.of(AvelGraphAccess.sampled("sceneTex"), AvelGraphAccess.sampled("waterTex"), AvelGraphAccess.sampled("normalTex"), AvelGraphAccess.sampled("surfaceTex"), AvelGraphAccess.sampled(DEPTH), AvelGraphAccess.previous("historyTex", 1), AvelGraphAccess.color("sceneTex"), AvelGraphAccess.color("historyTex")), new AvelGraphCondition.Parameter("REFLECTIONS"), AvelGraphPin.FREE, true);
        AvelGraphNode rays = screen("rays", List.of(DEPTH, "shadowDepth"), "raysTex").withCondition(new AvelGraphCondition.All(List.of(new AvelGraphCondition.Parameter("GODRAYS"), new AvelGraphCondition.Parameter("SHADOWS"))));
        AvelGraphNode bloomMips = AvelGraphNode.of("bloomMips", AvelGraphWork.MIPMAPS, AvelGraphAccess.of("sceneTex", AvelGraphUsage.MIPMAP)).withCondition(new AvelGraphCondition.Parameter("BLOOM"));
        AvelGraphNode bloom = screen("bloom", List.of("sceneTex"), "sceneTex").withCondition(new AvelGraphCondition.Parameter("BLOOM"));
        AvelGraphNode debug = screen("debug", List.of("sceneTex"), "debugTex");
        AvelGraphNode output = screen("final", List.of("sceneTex", "raysTex"), OUTPUT);
        List<AvelGraphView> views = List.of(new AvelGraphView.Camera(CAMERA), new AvelGraphView.Shadow(SUN, 1));
        return new AvelGraphPipeline(views, resources, List.of(shadow, clouds, sky, terrain, entities, copyDepth, lighting, water, weather, reflections, rays, bloomMips, bloom, debug, output), parameters);
    }

    private static AvelGraphResource.Texture texture(String id, String format) {
        return AvelGraphResource.Texture.of(id, format, AvelGraphSize.RENDER);
    }

    private static AvelGraphNode cameraDraw(String id, AvelGraphRaster raster, List<AvelGraphGeometry> geometry, AvelGraphAccess... accesses) {
        AvelGraphWork.SceneDraw draw = new AvelGraphWork.SceneDraw(CAMERA, AvelGraphDrawFilter.of(geometry.toArray(new AvelGraphGeometry[0])), 0, Map.of(), AvelGraphShader.of(id + ".avsl"), raster, Map.of());
        return AvelGraphNode.of(id, draw, accesses);
    }

    private static AvelGraphNode screen(String id, List<String> samples, String draw) {
        return AvelGraphFixtures.screen(id, samples, draw).withWork(AvelGraphWork.Fullscreen.of(AvelGraphShader.of(id + ".avsl")));
    }

    @Test
    void stepsFollowHostAnchors() {
        AvelFramePlan plan = compile(FRAME);

        assertEquals(List.of("shadow", "clouds", "sky", "terrain", "entities", "copyDepth", "lighting", "water", "weather", "reflections", "rays", "bloomMips", "bloom", "final"), order(plan));
        assertEquals(List.of(plan.stepOf("sky"), plan.stepOf("terrain") + 1), AvelGraphFixtures.span(plan.segment(AvelGraphAnchor.OPAQUE_TERRAIN)));
        assertEquals(List.of(plan.stepOf("entities"), plan.stepOf("entities") + 1), AvelGraphFixtures.span(plan.segment(AvelGraphAnchor.OPAQUE_OBJECTS)));
        assertTrue(plan.segment(AvelGraphAnchor.HAND).isEmpty());
        assertEquals(List.of(plan.stepOf("water"), plan.stepOf("weather") + 1), AvelGraphFixtures.span(plan.segment(AvelGraphAnchor.TRANSLUCENT)));
        assertEquals(List.of(plan.stepOf("weather") + 1, plan.stepOf("weather") + 1), AvelGraphFixtures.span(plan.segment(AvelGraphAnchor.REST)));
    }

    @Test
    void unreadDebugNodeCulled() {
        AvelFramePlan plan = compile(FRAME);

        assertEquals(-1, plan.stepOf("debug"));
        assertEquals(-1, plan.resourceIndex("debugTex"));
    }

    @Test
    void residencyFollowsUse() {
        AvelFramePlan plan = compile(FRAME);

        assertEquals(AvelPlanResource.Residency.PAIR, residency(plan, "sceneTex"));
        assertEquals(AvelPlanResource.Residency.HISTORY, residency(plan, "historyTex"));
        assertEquals(2, plan.resources().get(plan.resourceIndex("historyTex")).textures().size());
        assertEquals(AvelPlanResource.Residency.SINGLE, residency(plan, "cloudMap"));
        assertEquals(AvelPlanResource.Residency.HOST, residency(plan, OUTPUT));
        assertTrue(plan.resources().get(plan.resourceIndex(OUTPUT)).textures().isEmpty());
    }

    @Test
    void raysReuseWaterTexture() {
        AvelFramePlan plan = compile(FRAME);

        assertEquals(textures(plan, "waterTex"), textures(plan, "raysTex"));
        assertNotEquals(textures(plan, "waterTex"), textures(plan, "normalTex"));
    }

    @Test
    void lightingPingPongsScene() {
        AvelFramePlan plan = compile(FRAME);

        assertEquals(AvelPlanAccess.Side.CURRENT, access(plan, "lighting", "sceneTex", AvelGraphUsage.SAMPLED).side());
        assertEquals(AvelPlanAccess.Side.NEXT, access(plan, "lighting", "sceneTex", AvelGraphUsage.COLOR_ATTACHMENT).side());
        assertEquals(List.of(plan.resourceIndex("sceneTex")), run(plan, "lighting").flipsAfter());
        assertEquals(AvelPlanAccess.Side.CURRENT, access(plan, "water", "sceneTex", AvelGraphUsage.COLOR_ATTACHMENT).side());
    }

    @Test
    void reflectionsWaitForTranslucentDraws() {
        AvelFramePlan plan = compile(FRAME);

        assertTrue(barrier(plan, "reflections", "sceneTex", AvelGraphUsage.SAMPLED).hasSource(AvelGraphUsage.COLOR_ATTACHMENT));
        assertTrue(AvelGraphFixtures.segmentBarrier(plan, AvelGraphAnchor.TRANSLUCENT, "solidDepth", AvelGraphUsage.SAMPLED).hasSource(AvelGraphUsage.COPY_TARGET));
    }

    @Test
    void segmentMembersSynchronizeOnlyAtSegmentStart() {
        AvelFramePlan plan = compile(FRAME);
        AvelPlanSegment opaque = plan.segment(AvelGraphAnchor.OPAQUE_TERRAIN);

        for (int step = opaque.first(); step < opaque.end(); step++) assertTrue(plan.steps().get(step).barriers().isEmpty(), "member step " + step + " carries barriers");
        assertTrue(AvelGraphFixtures.segmentBarrier(plan, AvelGraphAnchor.OPAQUE_TERRAIN, "normalTex", AvelGraphUsage.COLOR_ATTACHMENT).hasSource(AvelGraphUsage.COPY_TARGET));
    }

    @Test
    void clearsFoldOrRunAtFrameStart() {
        AvelFramePlan plan = compile(FRAME);
        List<Integer> frameStart = new ArrayList<>();
        for (AvelPlanStep step : plan.steps().subList(0, plan.stepOf("shadow"))) frameStart.addAll(((AvelPlanStep.Clear) step).resources());

        assertTrue(frameStart.contains(plan.resourceIndex("sceneTex")));
        assertTrue(frameStart.contains(plan.resourceIndex("shadowDepth")));
        assertEquals(AvelPlanAttachment.Load.LOAD, attachment(plan, "terrain", "normalTex").load());
        assertEquals(AvelPlanAttachment.Load.LOAD, attachment(plan, "water", "waterTex").load());
        assertTrue(clearedRightBefore(plan, plan.segment(AvelGraphAnchor.OPAQUE_TERRAIN).first(), "normalTex"));
        assertTrue(clearedRightBefore(plan, plan.segment(AvelGraphAnchor.TRANSLUCENT).first(), "waterTex"));
        assertEquals(AvelPlanAttachment.Load.DONT_CARE, attachment(plan, "rays", "raysTex").load());
        assertEquals(AvelPlanAttachment.Store.STORE, attachment(plan, "final", OUTPUT).store());
    }

    @Test
    void runtimeConditionsUseFlagsAndLiveParameters() {
        AvelFramePlan plan = compile(FRAME);

        assertEquals(new AvelPlanCondition.Flag(plan.flagIndex("shadow_frame")), run(plan, "shadow").condition());
        assertEquals(new AvelPlanCondition.Parameter(plan.parameterIndex("REFLECTIONS")), run(plan, "reflections").condition());
        assertEquals(AvelPlanCondition.ALWAYS, run(plan, "bloom").condition());
        assertEquals(List.of("REFLECTIONS", "EXPOSURE"), plan.parameters().stream().map(AvelGraphParameter::id).toList());
    }

    @Test
    void runningPlanAllocatesNothing() {
        AvelFramePlan plan = compile(FRAME);
        AvelPlanState state = plan.newState();
        AvelGraphLiveEdits live = new AvelGraphLiveEdits();
        live.put(new AvelGraphEdit("mod", 0, new AvelGraphOperation.SetParameter("EXPOSURE", 2.0)), new AvelGraphLifetime(0, 100, 100), 0);
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long checksum = 0;
        for (int frame = 0; frame < 2000; frame++) checksum += executeFrame(plan, state, live, frame);
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int frame = 2000; frame < 4000; frame++) checksum += executeFrame(plan, state, live, frame);
        long allocated = threads.getCurrentThreadAllocatedBytes() - before;

        assertTrue(checksum != 0);
        // The smallest object takes 16 bytes, so one allocation per frame would add at least 32000; the probe itself costs a few bytes.
        assertTrue(allocated < 1000, allocated + " bytes allocated over 2000 frames");
    }

    private static long executeFrame(AvelFramePlan plan, AvelPlanState state, AvelGraphLiveEdits live, long now) {
        live.beginFrame(plan, now);
        live.writeParameters(plan, state, now);
        state.setFlag(0, (now & 1) == 0);
        long checksum = 0;
        List<AvelPlanStep> steps = plan.steps();
        for (int i = 0; i < steps.size(); i++) {
            AvelPlanStep step = steps.get(i);
            if (step instanceof AvelPlanStep.Clear clear) {
                for (int j = 0; j < clear.resources().size(); j++) checksum += state.texture(clear.resources().get(j), AvelPlanAccess.Side.CURRENT, 0);
                continue;
            }
            AvelPlanStep.Run run = (AvelPlanStep.Run) step;
            if (!run.condition().test(state)) continue;
            for (int j = 0; j < run.accesses().size(); j++) checksum += state.texture(run.accesses().get(j)) + 2;
            state.flip(run.flipsAfter());
        }
        state.endFrame();
        return checksum;
    }

    /** Whether a clear step of resource sits among the clear steps directly before step. */
    private static boolean clearedRightBefore(AvelFramePlan plan, int step, String resource) {
        for (int i = step - 1; i >= 0 && plan.steps().get(i) instanceof AvelPlanStep.Clear clear; i--) {
            if (clear.resources().contains(plan.resourceIndex(resource))) return true;
        }
        return false;
    }

    private static AvelPlanResource.Residency residency(AvelFramePlan plan, String resource) {
        return plan.resources().get(plan.resourceIndex(resource)).residency();
    }

    private static List<Integer> textures(AvelFramePlan plan, String resource) {
        return plan.resources().get(plan.resourceIndex(resource)).textures();
    }
}

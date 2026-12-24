package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.CAMERA;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.DEPTH;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.SUN;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.access;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.attachment;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.barrier;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.clears;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.color;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.hostDepth;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.order;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.pipeline;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.problems;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.run;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.scene;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AvelGraphCompilerTest {
    private static final List<AvelGraphGeometry> TERRAIN = List.of(AvelGraphGeometry.TERRAIN_SOLID);
    private static final List<AvelGraphGeometry> WATER = List.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT);
    private static final List<AvelGraphGeometry> ENTITIES = List.of(AvelGraphGeometry.ENTITIES);

    @Test
    void unknownResourceNamesNodeAndResource() {
        AvelGraphPipeline pipeline = pipeline(List.of(output()), screen("final", List.of("missing"), OUTPUT));

        AvelGraphProblem problem = problems(pipeline).get(0);

        assertEquals("final", problem.node());
        assertEquals("missing", problem.resource());
    }

    @Test
    void duplicateNodeIdRejected() {
        AvelGraphPipeline pipeline = pipeline(List.of(output()), screen("final", List.of(), OUTPUT), screen("final", List.of(), OUTPUT));

        assertTrue(problems(pipeline).get(0).message().contains("duplicate node id"));
    }

    @Test
    void colorAttachmentOnDepthTextureRejected() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), hostDepth()), screen("final", List.of(), OUTPUT, DEPTH));

        AvelGraphProblem problem = problems(pipeline).get(0);

        assertEquals(DEPTH, problem.resource());
        assertTrue(problem.message().contains("COLOR_ATTACHMENT"));
    }

    @Test
    void readingDeeperThanHistoryRejected() {
        AvelGraphResource.Texture history = color("history").withHistory(1).withClear(AvelGraphClear.KEEP);
        AvelGraphNode node = new AvelGraphNode("final", AvelGraphWork.Fullscreen.of(AvelGraphShader.of("final.fsh")), List.of(AvelGraphAccess.previous("history", 2), AvelGraphAccess.color(OUTPUT)), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);

        AvelGraphProblem problem = problems(pipeline(List.of(output(), history), node)).get(0);

        assertEquals("history", problem.resource());
        assertTrue(problem.message().contains("2 frames back"));
    }

    @Test
    void hostResourceMustKeepContents() {
        AvelGraphPipeline pipeline = pipeline(List.of(output().withClear(AvelGraphClear.TRANSPARENT)), screen("final", List.of(), OUTPUT));

        assertEquals(OUTPUT, problems(pipeline).get(0).resource());
    }

    @Test
    void cameraDrawMixingSegmentsRejected() {
        AvelGraphNode draw = scene("terrain", List.of(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_TRANSLUCENT), AvelGraphAccess.color(OUTPUT));

        AvelGraphProblem problem = problems(pipeline(List.of(output()), draw)).get(0);

        assertEquals("terrain", problem.node());
        assertTrue(problem.message().contains("split the node"));
    }

    @Test
    void geometryClaimedTwiceInCameraRejected() {
        AvelGraphPipeline pipeline = pipeline(List.of(output()), scene("a", TERRAIN, AvelGraphAccess.color(OUTPUT)), scene("b", TERRAIN, AvelGraphAccess.color(OUTPUT)));

        AvelGraphProblem problem = problems(pipeline).get(0);

        assertEquals("b", problem.node());
        assertTrue(problem.message().contains("node 'a' already draws"));
    }

    @Test
    void extraViewRedrawsCameraGeometry() {
        AvelGraphResource.Texture shadow = AvelGraphResource.Texture.of("shadow", "DEPTH32F", new AvelGraphSize.ShadowMap(SUN)).withClear(new AvelGraphClear.Depth(1.0f));
        AvelGraphNode shadowDraw = AvelGraphNode.of("shadow", AvelGraphWork.SceneDraw.of(SUN, AvelGraphShader.of("shadow.glsl"), AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.depth("shadow"));
        AvelGraphNode terrain = scene("terrain", TERRAIN, AvelGraphAccess.sampled("shadow"), AvelGraphAccess.color(OUTPUT));

        AvelFramePlan plan = compile(pipeline(List.of(output(), shadow), shadowDraw, terrain));

        assertEquals(List.of("shadow", "terrain"), order(plan));
    }

    @Test
    void copyNodeNeedsSourceAndTarget() {
        AvelGraphNode copy = AvelGraphNode.of("copy", AvelGraphWork.COPY, AvelGraphAccess.of(OUTPUT, AvelGraphUsage.COPY_TARGET));

        assertTrue(problems(pipeline(List.of(output()), copy)).get(0).message().contains("exactly one COPY_SOURCE"));
    }

    @Test
    void blendingIntoSampledResourceRejected() {
        AvelGraphWork.Fullscreen blended = new AvelGraphWork.Fullscreen(AvelGraphShader.of("glow.fsh"), AvelGraphRaster.SCREEN.withBlend(AvelGraphBlend.ADD), AvelGraphViewport.FULL, false);
        AvelGraphNode glow = AvelGraphNode.of("glow", blended, AvelGraphAccess.sampled("scene"), AvelGraphAccess.color("scene"));

        AvelGraphProblem problem = problems(pipeline(List.of(output(), color("scene")), glow, screen("final", List.of("scene"), OUTPUT))).get(0);

        assertEquals("glow", problem.node());
        assertEquals("scene", problem.resource());
    }

    @Test
    void conditionOnUnknownParameterRejected() {
        AvelGraphNode node = screen("final", List.of(), OUTPUT).withCondition(new AvelGraphCondition.Parameter("BLOOM"));

        AvelGraphProblem problem = problems(pipeline(List.of(output()), node)).get(0);

        assertEquals("final", problem.node());
        assertEquals("BLOOM", problem.resource());
    }

    @Test
    void cascadedShadowNeedsArrayTexture() {
        AvelGraphView.Shadow cascaded = new AvelGraphView.Shadow("cascades", 4);
        AvelGraphResource.Texture flat = AvelGraphResource.Texture.of("shadow", "DEPTH32F", new AvelGraphSize.ShadowMap("cascades")).withClear(new AvelGraphClear.Depth(1.0f));
        AvelGraphNode draw = AvelGraphNode.of("shadow", AvelGraphWork.SceneDraw.of("cascades", AvelGraphShader.of("shadow.glsl"), AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.depth("shadow"));
        AvelGraphPipeline pipeline = new AvelGraphPipeline(List.of(new AvelGraphView.Camera(CAMERA), cascaded), List.of(flat, output()), List.of(draw, screen("final", List.of("shadow"), OUTPUT)), List.of());

        assertTrue(problems(pipeline).get(0).message().contains("4 cascades"));
    }

    @Test
    void mipmapsOfSingleLevelRejected() {
        AvelGraphNode mips = AvelGraphNode.of("mips", AvelGraphWork.MIPMAPS, AvelGraphAccess.of("scene", AvelGraphUsage.MIPMAP));

        AvelGraphProblem problem = problems(pipeline(List.of(output(), color("scene")), screen("fill", List.of(), "scene"), mips, screen("final", List.of("scene"), OUTPUT))).get(0);

        assertEquals("mips", problem.node());
        assertEquals("scene", problem.resource());
    }

    @Test
    void attachmentsOfDifferentSizeRejected() {
        AvelGraphResource.Texture half = AvelGraphResource.Texture.of("half", "RGBA16F", new AvelGraphSize.Scaled(0.5f, 0.5f));

        AvelGraphProblem problem = problems(pipeline(List.of(output(), color("a"), half), screen("both", List.of(), "a", "half"), screen("final", List.of("a", "half"), OUTPUT))).get(0);

        assertEquals("both", problem.node());
    }

    @Test
    void indirectDispatchNeedsIndirectAccess() {
        AvelGraphNode splat = AvelGraphNode.of("splat", new AvelGraphWork.Compute(AvelGraphShader.of("splat.csh"), new AvelGraphDispatch.Indirect("args", 0)), AvelGraphAccess.of(OUTPUT, AvelGraphUsage.STORAGE_WRITE));

        AvelGraphProblem problem = problems(pipeline(List.of(output(), AvelGraphResource.Buffer.of("args", 12, new AvelGraphSize.Fixed(1, 1, 1))), splat)).get(0);

        assertEquals("splat", problem.node());
    }

    @Test
    void pinnedFlipOfHistoryResourceRejected() {
        AvelGraphResource.Texture history = color("history").withHistory(1).withClear(AvelGraphClear.KEEP);
        AvelGraphNode node = screen("final", List.of("history"), OUTPUT).withPin(new AvelGraphPin.Classic(List.of("history"), true));

        AvelGraphProblem problem = problems(pipeline(List.of(output(), history), node)).get(0);

        assertEquals("final", problem.node());
        assertEquals("history", problem.resource());
    }

    @Test
    void nonLiveParameterFoldsAwayNode() {
        AvelGraphParameter bloom = AvelGraphParameter.toggle("BLOOM", false, false);
        AvelGraphNode glow = screen("glow", List.of(), OUTPUT).withCondition(new AvelGraphCondition.Parameter("BLOOM"));

        AvelFramePlan plan = compile(pipeline(List.of(output()), List.of(bloom), glow, screen("final", List.of(), OUTPUT)));

        assertEquals(List.of("final"), order(plan));
    }

    @Test
    void liveParameterStaysRuntimeCondition() {
        AvelGraphParameter bloom = AvelGraphParameter.toggle("BLOOM", false, true);
        AvelGraphNode glow = screen("glow", List.of(), OUTPUT).withCondition(new AvelGraphCondition.Parameter("BLOOM"));

        AvelFramePlan plan = compile(pipeline(List.of(output()), List.of(bloom), glow));
        AvelPlanState state = plan.newState();

        assertEquals(new AvelPlanCondition.Parameter(plan.parameterIndex("BLOOM")), run(plan, "glow").condition());
        assertFalse(run(plan, "glow").condition().test(state));
        state.parameters()[plan.parameterIndex("BLOOM")] = 1.0f;
        assertTrue(run(plan, "glow").condition().test(state));
    }

    @Test
    void dimensionConditionFolds() {
        AvelGraphNode nether = screen("nether", List.of(), OUTPUT).withCondition(new AvelGraphCondition.Dimension("minecraft:the_nether"));
        AvelGraphNode notNether = screen("other", List.of(), OUTPUT).withCondition(new AvelGraphCondition.Not(new AvelGraphCondition.Dimension("minecraft:the_nether")));
        AvelGraphPipeline pipeline = pipeline(List.of(output()), nether, notNether);

        assertEquals(List.of("other"), order(compile(pipeline)));
        assertEquals(List.of("nether"), order(AvelGraphCompiler.compile(pipeline, "minecraft:the_nether")));
    }

    @Test
    void flagStaysRuntimeCondition() {
        AvelGraphNode node = screen("final", List.of(), OUTPUT).withCondition(new AvelGraphCondition.All(List.of(new AvelGraphCondition.Flag("shadow_frame"), AvelGraphCondition.ALWAYS)));

        AvelFramePlan plan = compile(pipeline(List.of(output()), node));
        AvelPlanState state = plan.newState();
        AvelPlanCondition condition = run(plan, "final").condition();

        assertEquals(new AvelPlanCondition.Flag(plan.flagIndex("shadow_frame")), condition);
        state.setFlag(plan.flagIndex("shadow_frame"), true);
        assertTrue(condition.test(state));
    }

    @Test
    void unreadNodesCulledTransitively() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a"), color("b")), screen("makeA", List.of(), "a"), screen("makeB", List.of("a"), "b"), screen("final", List.of(), OUTPUT));

        AvelFramePlan plan = compile(pipeline);

        assertEquals(List.of("final"), order(plan));
        assertEquals(-1, plan.resourceIndex("a"));
    }

    @Test
    void coveringWriteCullsEarlierWriter() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a")), screen("first", List.of(), "a"), screen("second", List.of(), "a"), screen("final", List.of("a"), OUTPUT));

        assertEquals(List.of("second", "final"), order(compile(pipeline)));
    }

    @Test
    void partialWriteKeepsEarlierWriter() {
        AvelGraphWork.Fullscreen blended = new AvelGraphWork.Fullscreen(AvelGraphShader.of("second.fsh"), AvelGraphRaster.SCREEN.withBlend(AvelGraphBlend.ALPHA), AvelGraphViewport.FULL, false);
        AvelGraphNode second = AvelGraphNode.of("second", blended, AvelGraphAccess.color("a"));
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a")), screen("first", List.of(), "a"), second, screen("final", List.of("a"), OUTPUT));

        assertEquals(List.of("first", "second", "final"), order(compile(pipeline)));
    }

    @Test
    void keptResourceKeepsLaterWriterAlive() {
        AvelGraphResource.Texture kept = color("kept").withClear(AvelGraphClear.KEEP);
        AvelGraphPipeline pipeline = pipeline(List.of(output(), kept), screen("final", List.of("kept"), OUTPUT), screen("update", List.of(), "kept"));

        assertEquals(List.of("final", "update"), order(compile(pipeline)));
    }

    @Test
    void historyReadKeepsWriterAlive() {
        AvelGraphResource.Texture history = color("history").withHistory(1).withClear(AvelGraphClear.KEEP);
        AvelGraphNode reader = new AvelGraphNode("final", AvelGraphWork.Fullscreen.of(AvelGraphShader.of("final.fsh")), List.of(AvelGraphAccess.previous("history", 1), AvelGraphAccess.color(OUTPUT)), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);

        AvelFramePlan plan = compile(pipeline(List.of(output(), history), reader, screen("write", List.of(), "history")));

        assertEquals(List.of("final", "write"), order(plan));
    }

    @Test
    void externalEffectDrawsIntoAttachmentWithoutRaster() {
        AvelGraphNode upscale = AvelGraphNode.of("upscale", new AvelGraphWork.External("vendor:upscale"), AvelGraphAccess.sampled("scene"), AvelGraphAccess.color(OUTPUT));
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("scene")), screen("scene", List.of(), "scene"), upscale);

        AvelFramePlan plan = compile(pipeline);

        assertEquals(List.of("scene", "upscale"), order(plan));
    }

    @Test
    void sceneDrawSamplesHostDepthItOnlyTests() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("scene"), hostDepth()),
                scene("terrain", TERRAIN, AvelGraphAccess.color("scene"), AvelGraphAccess.depth(DEPTH)),
                scene("weather", List.of(AvelGraphGeometry.WEATHER), AvelGraphAccess.sampled(DEPTH), AvelGraphAccess.color("scene"), AvelGraphAccess.of(DEPTH, AvelGraphUsage.DEPTH_READ)),
                screen("final", List.of("scene"), OUTPUT));

        AvelFramePlan plan = compile(pipeline);

        assertEquals(List.of("terrain", "weather", "final"), order(plan));
    }

    @Test
    void screenWorkRunsInGapBetweenSegments() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("scene"), hostDepth()),
                scene("terrain", TERRAIN, AvelGraphAccess.color("scene"), AvelGraphAccess.depth(DEPTH)),
                screen("lighting", List.of("scene"), "scene"),
                scene("water", WATER, AvelGraphAccess.color("scene"), AvelGraphAccess.depth(DEPTH)),
                screen("final", List.of("scene"), OUTPUT));

        AvelFramePlan plan = compile(pipeline);

        assertEquals(List.of("terrain", "lighting", "water", "final"), order(plan));
        assertEquals(List.of(plan.stepOf("terrain"), plan.stepOf("terrain") + 1), AvelGraphFixtures.span(plan.segment(AvelGraphAnchor.OPAQUE_TERRAIN)));
        assertEquals(List.of(plan.stepOf("water"), plan.stepOf("water") + 1), AvelGraphFixtures.span(plan.segment(AvelGraphAnchor.TRANSLUCENT)));
        assertTrue(plan.segment(AvelGraphAnchor.REST).isEmpty());
        assertEquals(plan.stepOf("water") + 1, plan.segment(AvelGraphAnchor.REST).first());
    }

    @Test
    void segmentMembersRunInHostOrder() {
        AvelGraphPipeline pipeline = pipeline(List.of(output()),
                scene("lines", List.of(AvelGraphGeometry.LINES), AvelGraphAccess.color(OUTPUT)),
                scene("entities", ENTITIES, AvelGraphAccess.color(OUTPUT)),
                scene("blocks", List.of(AvelGraphGeometry.BLOCK_ENTITIES), AvelGraphAccess.color(OUTPUT)));

        assertEquals(List.of("entities", "blocks", "lines"), order(compile(pipeline)));
    }

    @Test
    void translucentBeforeOpaqueContradictsHost() {
        AvelGraphPipeline pipeline = pipeline(List.of(output()), scene("water", WATER, AvelGraphAccess.color(OUTPUT)), scene("terrain", TERRAIN, AvelGraphAccess.color(OUTPUT)));

        AvelGraphProblem problem = problems(pipeline).get(0);

        assertTrue(problem.message().startsWith("contradicts the host order"), problem.message());
        assertEquals(OUTPUT, problem.resource());
    }

    @Test
    void copyBetweenTerrainAndObjectsRunsAtHostBoundary() {
        AvelGraphResource terrainDepth = AvelGraphResource.Texture.of("terrainDepth", "DEPTH24", AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE);
        AvelGraphPipeline pipeline = pipeline(List.of(output(), hostDepth(), color("scene"), terrainDepth),
                scene("terrain", TERRAIN, AvelGraphAccess.color("scene"), AvelGraphAccess.depth(DEPTH)),
                AvelGraphNode.of("copy", AvelGraphWork.COPY, AvelGraphAccess.of(DEPTH, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of("terrainDepth", AvelGraphUsage.COPY_TARGET)),
                scene("entities", ENTITIES, AvelGraphAccess.sampled("terrainDepth"), AvelGraphAccess.color("scene"), AvelGraphAccess.depth(DEPTH)),
                screen("final", List.of("scene"), OUTPUT));

        AvelFramePlan plan = compile(pipeline);

        assertEquals(List.of("terrain", "copy", "entities", "final"), order(plan));
        assertEquals(plan.stepOf("terrain") + 1, plan.segment(AvelGraphAnchor.OPAQUE_TERRAIN).end());
        assertTrue(plan.segment(AvelGraphAnchor.OPAQUE_OBJECTS).first() > plan.stepOf("copy"));
    }

    @Test
    void nodeTrappedInsideSegmentFormsCycle() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a"), color("b")),
                scene("blocks", List.of(AvelGraphGeometry.BLOCK_ENTITIES), AvelGraphAccess.color("a")),
                screen("between", List.of("a"), "b"),
                scene("entities", ENTITIES, AvelGraphAccess.sampled("b"), AvelGraphAccess.color(OUTPUT)));

        AvelGraphProblem problem = problems(pipeline).get(0);

        assertTrue(problem.message().contains("cycle"), problem.message());
        assertFalse(problem.message().startsWith("contradicts"), problem.message());
        assertTrue(problem.message().contains("'between'"), problem.message());
    }

    @Test
    void memberSamplingAgainstHostOrderRejected() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a")),
                scene("entities", ENTITIES, AvelGraphAccess.color("a")),
                scene("terrain", TERRAIN, AvelGraphAccess.sampled("a"), AvelGraphAccess.color(OUTPUT)));

        AvelGraphProblem problem = problems(pipeline).get(0);

        assertEquals("terrain", problem.node());
        assertEquals("a", problem.resource());
    }

    @Test
    void feedbackPairsResourceAndFlipsAfterNode() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("scene")), screen("fill", List.of(), "scene"), screen("blur", List.of("scene"), "scene"), screen("final", List.of("scene"), OUTPUT));

        AvelFramePlan plan = compile(pipeline);
        int scene = plan.resourceIndex("scene");
        AvelPlanState state = plan.newState();
        int written = state.texture(access(plan, "blur", "scene", AvelGraphUsage.COLOR_ATTACHMENT));
        state.flip(run(plan, "blur").flipsAfter());

        assertEquals(AvelPlanResource.Residency.PAIR, plan.resources().get(scene).residency());
        assertEquals(AvelPlanAccess.Side.CURRENT, access(plan, "blur", "scene", AvelGraphUsage.SAMPLED).side());
        assertEquals(AvelPlanAccess.Side.NEXT, access(plan, "blur", "scene", AvelGraphUsage.COLOR_ATTACHMENT).side());
        assertEquals(List.of(scene), run(plan, "blur").flipsAfter());
        assertEquals(written, state.texture(access(plan, "final", "scene", AvelGraphUsage.SAMPLED)));
    }

    @Test
    void onlyAClassicSceneDrawSamplesTheHostDepthItTests() {
        AvelGraphNode draw = AvelGraphNode.of("solid", AvelGraphWork.SceneDraw.of(CAMERA, AvelGraphShader.of("solid"), AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.of(DEPTH, AvelGraphUsage.SAMPLED), AvelGraphAccess.of("scene", AvelGraphUsage.COLOR_ATTACHMENT), AvelGraphAccess.depth(DEPTH));
        List<AvelGraphResource> resources = List.of(output(), color("scene"), hostDepth());
        AvelGraphNode last = screen("final", List.of("scene"), OUTPUT);

        AvelFramePlan plan = compile(pipeline(resources, draw.withPin(new AvelGraphPin.Classic(List.of(), false)), last));

        assertEquals(AvelPlanResource.Residency.HOST, plan.resources().get(plan.resourceIndex(DEPTH)).residency());
        assertFalse(problems(pipeline(resources, draw, last)).isEmpty());
    }

    @Test
    void inPlaceWriteStaysSingle() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("scene")), screen("fill", List.of(), "scene"), screen("final", List.of("scene"), OUTPUT));

        AvelFramePlan plan = compile(pipeline);

        assertEquals(AvelPlanResource.Residency.SINGLE, plan.resources().get(plan.resourceIndex("scene")).residency());
        assertTrue(run(plan, "fill").flipsAfter().isEmpty());
    }

    @Test
    void historyRingRotatesEachFrame() {
        AvelGraphResource.Texture history = color("history").withHistory(2).withClear(AvelGraphClear.KEEP);
        AvelGraphNode accumulate = new AvelGraphNode("accumulate", AvelGraphWork.Fullscreen.of(AvelGraphShader.of("taa.fsh")), List.of(AvelGraphAccess.previous("history", 1), AvelGraphAccess.previous("history", 2), AvelGraphAccess.color("history")), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
        AvelFramePlan plan = compile(pipeline(List.of(output(), history), accumulate, screen("final", List.of("history"), OUTPUT)));
        int resource = plan.resourceIndex("history");
        AvelPlanState state = plan.newState();

        int current = state.texture(resource, AvelPlanAccess.Side.CURRENT, 0);
        int previous = state.texture(resource, AvelPlanAccess.Side.CURRENT, 1);
        state.endFrame();

        assertEquals(3, plan.resources().get(resource).textures().size());
        assertEquals(current, state.texture(resource, AvelPlanAccess.Side.CURRENT, 1));
        assertEquals(previous, state.texture(resource, AvelPlanAccess.Side.CURRENT, 2));
    }

    @Test
    void readAfterWriteGetsBarrier() {
        AvelFramePlan plan = compile(pipeline(List.of(output(), color("a")), screen("make", List.of(), "a"), screen("final", List.of("a"), OUTPUT)));

        AvelPlanBarrier barrier = barrier(plan, "final", "a", AvelGraphUsage.SAMPLED);

        assertNotNull(barrier);
        assertEquals(AvelGraphUsage.COLOR_ATTACHMENT.mask(), barrier.sourceUsages());
    }

    @Test
    void readAfterReadNeedsNoBarrier() {
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a"), color("b")), screen("make", List.of(), "a"), screen("blur", List.of("a"), "b"), screen("final", List.of("a", "b"), OUTPUT));

        assertNull(barrier(compile(pipeline), "final", "a", AvelGraphUsage.SAMPLED));
    }

    @Test
    void conditionalWritersAccumulateSources() {
        AvelGraphNode storage = new AvelGraphNode("splat", new AvelGraphWork.Compute(AvelGraphShader.of("splat.csh"), new AvelGraphDispatch.Groups(8, 8, 1)), List.of(AvelGraphAccess.of("a", AvelGraphUsage.STORAGE_WRITE)), new AvelGraphCondition.Flag("splat"), AvelGraphPin.FREE, true);
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a")), screen("make", List.of(), "a"), storage, screen("final", List.of("a"), OUTPUT));

        AvelPlanBarrier barrier = barrier(compile(pipeline), "final", "a", AvelGraphUsage.SAMPLED);

        assertTrue(barrier.hasSource(AvelGraphUsage.STORAGE_WRITE));
        assertTrue(barrier.hasSource(AvelGraphUsage.COLOR_ATTACHMENT));
    }

    @Test
    void readWaitsForStepThatSamplesAndWritesTheSameTexture() {
        AvelGraphNode storage = new AvelGraphNode("splat", new AvelGraphWork.Compute(AvelGraphShader.of("splat.csh"), new AvelGraphDispatch.Groups(8, 8, 1)), List.of(AvelGraphAccess.of("a", AvelGraphUsage.STORAGE_WRITE), AvelGraphAccess.of("a", AvelGraphUsage.SAMPLED)), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
        AvelGraphPipeline pipeline = pipeline(List.of(output(), color("a")), screen("make", List.of(), "a"), storage, screen("final", List.of("a"), OUTPUT));

        AvelPlanBarrier barrier = barrier(compile(pipeline), "final", "a", AvelGraphUsage.SAMPLED);

        assertTrue(barrier.hasSource(AvelGraphUsage.STORAGE_WRITE));
    }

    /** A pass after the one that generated mips reads the other texture of the pair, whose lower levels nothing filled. */
    @Test
    void onlyContentsWithGeneratedMipsAreSampledWithThem() {
        AvelGraphPin.Classic flips = new AvelGraphPin.Classic(List.of("a"), true);
        AvelGraphNode mips = AvelGraphNode.of("mips", AvelGraphWork.MIPMAPS, AvelGraphAccess.of("a", AvelGraphUsage.MIPMAP)).withPin(new AvelGraphPin.Classic(List.of(), false));
        AvelFramePlan plan = compile(pipeline(List.of(output(), color("a").withMipLevels(0)), screen("make", List.of(), "a"), screen("before", List.of("a"), "a").withPin(flips), mips, screen("taa", List.of("a"), "a").withPin(flips), screen("fxaa", List.of("a"), "a").withPin(flips), screen("final", List.of("a"), OUTPUT)));

        List<String> mipmapped = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run && run.accesses().stream().anyMatch(access -> access.usage() == AvelGraphUsage.SAMPLED && access.isMipmapped())) mipmapped.add(run.node().id());
        }

        assertEquals(List.of("taa"), mipmapped);
    }

    @Test
    void firstAccessWaitsForPreviousFrame() {
        AvelFramePlan plan = compile(pipeline(List.of(output(), color("a")), screen("make", List.of(), "a"), screen("final", List.of("a"), OUTPUT)));

        AvelPlanBarrier barrier = barrier(plan, "make", "a", AvelGraphUsage.COLOR_ATTACHMENT);

        assertEquals(AvelGraphUsage.SAMPLED.mask(), barrier.sourceUsages());
    }

    @Test
    void clearFoldsIntoFirstDraw() {
        AvelFramePlan plan = compile(pipeline(List.of(output(), color("a")), screen("make", List.of(), "a"), screen("final", List.of("a"), OUTPUT)));

        assertEquals(AvelPlanAttachment.Load.CLEAR, attachment(plan, "make", "a").load());
        assertTrue(clears(plan).isEmpty());
    }

    @Test
    void conditionalFirstUseGetsClearStepBeforeIt() {
        AvelGraphNode make = screen("make", List.of(), "a").withCondition(new AvelGraphCondition.Flag("rain"));
        AvelFramePlan plan = compile(pipeline(List.of(output(), color("a")), screen("other", List.of(), OUTPUT), make, screen("final", List.of("a"), OUTPUT)));
        int step = plan.stepOf("make");

        assertEquals(List.of(plan.resourceIndex("a")), ((AvelPlanStep.Clear) plan.steps().get(step - 1)).resources());
        assertEquals(AvelPlanAttachment.Load.LOAD, attachment(plan, "make", "a").load());
    }

    @Test
    void pairClearsAtFrameStartBeforeFlips() {
        AvelGraphResource.Texture scene = color("scene").withClear(AvelGraphClear.FOG);
        AvelFramePlan plan = compile(pipeline(List.of(output(), scene), screen("fill", List.of(), "scene"), screen("blur", List.of("scene"), "scene"), screen("final", List.of("scene"), OUTPUT)));

        AvelPlanStep first = plan.steps().get(0);

        assertEquals(List.of(plan.resourceIndex("scene")), ((AvelPlanStep.Clear) first).resources());
        assertEquals(AvelPlanAttachment.Load.LOAD, attachment(plan, "fill", "scene").load());
    }

    @Test
    void frameStartClearsMergeBySize() {
        List<AvelGraphResource> resources = new ArrayList<>(List.of(output()));
        List<AvelGraphAccess> writes = new ArrayList<>();
        List<AvelGraphAccess> reads = new ArrayList<>(List.of(AvelGraphAccess.color(OUTPUT)));
        for (int i = 0; i < 9; i++) resources.add(color("full" + i).withHistory(1));
        resources.add(AvelGraphResource.Texture.of("half", "RGBA16F", new AvelGraphSize.Scaled(0.5f, 0.5f)).withHistory(1));
        resources.add(AvelGraphResource.Texture.of("depthHistory", "DEPTH32F", AvelGraphSize.RENDER).withHistory(1).withClear(new AvelGraphClear.Depth(1.0f)));
        for (AvelGraphResource resource : resources.subList(1, resources.size())) {
            if (!((AvelGraphResource.Texture) resource).isDepth()) writes.add(AvelGraphAccess.of(resource.id(), AvelGraphUsage.STORAGE_WRITE));
            reads.add(AvelGraphAccess.previous(resource.id(), 1));
        }
        AvelGraphNode depthWriter = AvelGraphNode.of("depthWriter", AvelGraphWork.SceneDraw.of(CAMERA, AvelGraphShader.of("terrain.glsl"), AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.depth("depthHistory")).withCondition(new AvelGraphCondition.Flag("write"));
        AvelGraphNode writer = new AvelGraphNode("write", new AvelGraphWork.Compute(AvelGraphShader.of("write.csh"), new AvelGraphDispatch.Scaled(1.0f, 1.0f)), writes, new AvelGraphCondition.Flag("write"), AvelGraphPin.FREE, true);
        AvelGraphNode reader = new AvelGraphNode("final", AvelGraphWork.Fullscreen.of(AvelGraphShader.of("final.fsh")), reads, AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);

        AvelFramePlan plan = compile(pipeline(resources, depthWriter, writer, reader));
        List<Integer> sizes = new ArrayList<>();
        for (AvelPlanStep.Clear clear : clears(plan)) sizes.add(clear.resources().size());

        assertEquals(List.of(8, 1, 1, 1), sizes);
        assertTrue(plan.steps().get(0) instanceof AvelPlanStep.Clear);
        assertTrue(plan.steps().get(3) instanceof AvelPlanStep.Clear);
    }

    @Test
    void dontCareLoadForCoveringFirstWrite() {
        AvelGraphResource.Texture rays = color("rays").withClear(AvelGraphClear.DONT_CARE);
        AvelFramePlan plan = compile(pipeline(List.of(output(), rays), screen("rays", List.of(), "rays"), screen("final", List.of("rays"), OUTPUT)));

        assertEquals(AvelPlanAttachment.Load.DONT_CARE, attachment(plan, "rays", "rays").load());
        assertEquals(AvelPlanAttachment.Store.STORE, attachment(plan, "rays", "rays").store());
        assertEquals(AvelPlanAttachment.Store.STORE, attachment(plan, "final", OUTPUT).store());
    }

    @Test
    void transientDepthNotStoredAfterLastUse() {
        AvelGraphResource.Texture depth = AvelGraphResource.Texture.of("localDepth", "DEPTH24", AvelGraphSize.RENDER).withClear(new AvelGraphClear.Depth(1.0f));
        AvelGraphNode draw = AvelGraphNode.of("draw", new AvelGraphWork.Fullscreen(AvelGraphShader.of("draw.fsh"), AvelGraphRaster.SCREEN.withDepthTest(new AvelGraphDepthTest(AvelGraphDepthTest.Compare.LESS_EQUAL, true)), AvelGraphViewport.FULL, false), AvelGraphAccess.color("a"), AvelGraphAccess.depth("localDepth"));

        AvelFramePlan plan = compile(pipeline(List.of(output(), color("a"), depth), draw, screen("final", List.of("a"), OUTPUT)));

        assertEquals(AvelPlanAttachment.Load.CLEAR, attachment(plan, "draw", "localDepth").load());
        assertEquals(AvelPlanAttachment.Store.DONT_CARE, attachment(plan, "draw", "localDepth").store());
    }
}

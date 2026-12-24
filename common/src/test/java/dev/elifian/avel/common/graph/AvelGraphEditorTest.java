package dev.elifian.avel.common.graph;

import static dev.elifian.avel.common.graph.AvelGraphFixtures.OUTPUT;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.OVERWORLD;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.color;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.compile;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.order;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.output;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.pipeline;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.scene;
import static dev.elifian.avel.common.graph.AvelGraphFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AvelGraphEditorTest {
    private static final String SWAY = "avel_swayMotion";
    private static final AvelGraphPipeline SCENE_FRAME = pipeline(List.of(output(), color("scene")), scene("terrain", List.of(AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.color("scene")), screen("final", List.of("scene"), OUTPUT));
    private static final AvelGraphPipeline BASE = pipeline(
            List.of(output(), color("scene")),
            List.of(AvelGraphParameter.of("STRENGTH", AvelGraphParameter.Type.FLOAT, 0.0, 2.0, 1.0, false), AvelGraphParameter.toggle("BLOOM", true, false)),
            screen("scene", List.of(), "scene"),
            screen("blur", List.of("scene"), "scene").withCondition(new AvelGraphCondition.Parameter("BLOOM")),
            screen("final", List.of("scene"), OUTPUT));

    private static AvelGraphEdit edit(String owner, int priority, AvelGraphOperation operation) {
        return new AvelGraphEdit(owner, priority, operation);
    }

    private static AvelGraphEditResult apply(AvelGraphEdit... edits) {
        return AvelGraphEditor.apply(BASE, List.of(edits), OVERWORLD);
    }

    @Test
    void replaceGivesOneDrawKindItsOwnShaderAndRaster() {
        AvelGraphNode terrain = SCENE_FRAME.node("terrain");
        AvelGraphRaster glintRaster = new AvelGraphRaster(AvelGraphBlend.ADD, Map.of(), AvelGraphDepthTest.HOST);
        AvelGraphWork.SceneDraw glinted = ((AvelGraphWork.SceneDraw) terrain.work()).withSubDraw(AvelGraphDrawKind.GLINT, new AvelGraphSubDraw(AvelGraphShader.of("glint.avsl"), glintRaster));

        AvelGraphEditResult result = AvelGraphEditor.apply(SCENE_FRAME, List.of(edit("mod", 0, new AvelGraphOperation.Replace(terrain.withWork(glinted)))), OVERWORLD);

        AvelGraphWork.SceneDraw draw = (AvelGraphWork.SceneDraw) result.pipeline().node("terrain").work();
        assertEquals(List.of(), result.problems());
        assertEquals(AvelGraphShader.of("glint.avsl"), draw.shaderFor(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphDrawKind.GLINT));
        assertEquals(glintRaster, draw.rasterFor(AvelGraphDrawKind.GLINT));
        assertEquals(draw.shaderFor(AvelGraphGeometry.TERRAIN_SOLID), draw.shaderFor(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphDrawKind.ITEM));
        assertEquals(draw.raster(), draw.rasterFor(null));
    }

    @Test
    void subDrawBlendingUndrawnResourceInvalid() {
        AvelGraphNode terrain = SCENE_FRAME.node("terrain");
        AvelGraphRaster strayBlend = new AvelGraphRaster(AvelGraphBlend.HOST, Map.of("elsewhere", AvelGraphBlend.ADD), AvelGraphDepthTest.HOST);
        AvelGraphWork.SceneDraw broken = ((AvelGraphWork.SceneDraw) terrain.work()).withSubDraw(AvelGraphDrawKind.EYES, new AvelGraphSubDraw(AvelGraphShader.of("eyes.avsl"), strayBlend));
        AvelGraphEdit replace = edit("mod", 0, new AvelGraphOperation.Replace(terrain.withWork(broken)));

        AvelGraphEditResult result = AvelGraphEditor.apply(SCENE_FRAME, List.of(replace), OVERWORLD);

        assertEquals(1, result.problems().size());
        assertEquals(AvelGraphEditProblem.Kind.INVALID, result.problems().get(0).kind());
        assertEquals(terrain, result.pipeline().node("terrain"));
    }

    @Test
    void staleEditReportedOthersApplied() {
        AvelGraphEdit stale = edit("player", 0, new AvelGraphOperation.Disable("bloom"));

        AvelGraphEditResult result = apply(stale, edit("player", 0, new AvelGraphOperation.SetParameter("STRENGTH", 1.5)));

        assertEquals(List.of(new AvelGraphEditProblem(stale, AvelGraphEditProblem.Kind.STALE, "unknown node 'bloom'")), result.problems());
        assertEquals(1.5, result.pipeline().parameter("STRENGTH").value());
    }

    @Test
    void higherPriorityWinsConflict() {
        AvelGraphEdit mod = edit("mod", 10, new AvelGraphOperation.SetParameter("STRENGTH", 2.0));
        AvelGraphEdit player = edit("player", 0, new AvelGraphOperation.SetParameter("STRENGTH", 0.5));

        AvelGraphEditResult result = apply(mod, player);

        assertEquals(2.0, result.pipeline().parameter("STRENGTH").value());
        assertEquals(1, result.problems().size());
        assertEquals(player, result.problems().get(0).edit());
        assertEquals(AvelGraphEditProblem.Kind.CONFLICT, result.problems().get(0).kind());
    }

    @Test
    void laterEditWinsTie() {
        AvelGraphEditResult result = apply(edit("a", 0, new AvelGraphOperation.SetParameter("STRENGTH", 2.0)), edit("b", 0, new AvelGraphOperation.SetParameter("STRENGTH", 0.5)));

        assertEquals(0.5, result.pipeline().parameter("STRENGTH").value());
    }

    @Test
    void sameOwnerSupersededSilently() {
        AvelGraphEditResult result = apply(edit("player", 0, new AvelGraphOperation.Disable("blur")), edit("player", 0, new AvelGraphOperation.Enable("blur")));

        assertTrue(result.problems().isEmpty());
        assertTrue(result.pipeline().node("blur").isEnabled());
    }

    @Test
    void outOfRangeParameterInvalid() {
        AvelGraphEditResult result = apply(edit("player", 0, new AvelGraphOperation.SetParameter("STRENGTH", 3.0)));

        assertEquals(AvelGraphEditProblem.Kind.INVALID, result.problems().get(0).kind());
        assertEquals(1.0, result.pipeline().parameter("STRENGTH").value());
    }

    @Test
    void insertBringsResourcesAndRunsAfterNeighbour() {
        AvelGraphNode vignette = screen("vignette", List.of("scene"), "vignetteTex");
        AvelGraphNode output = screen("final", List.of("vignetteTex"), OUTPUT);
        AvelGraphEditResult result = apply(edit("mod", 0, new AvelGraphOperation.Insert(new AvelGraphPosition.Node("blur", AvelGraphOperation.Placement.AFTER), vignette, List.of(color("vignetteTex")))), edit("mod", 0, new AvelGraphOperation.Replace(output)));

        assertTrue(result.problems().isEmpty());
        assertEquals(List.of("scene", "blur", "vignette", "final"), order(compile(result.pipeline())));
    }

    @Test
    void insertStaysNextToNeighbourAnEarlierOverlayDisabled() {
        AvelGraphNode glow = screen("glow", List.of("scene"), "scene");
        AvelGraphOperation.Insert insert = new AvelGraphOperation.Insert(new AvelGraphPosition.Node("blur", AvelGraphOperation.Placement.AFTER), glow, List.of());

        AvelGraphEditResult result = apply(edit("first", 0, new AvelGraphOperation.Disable("blur")), edit("second", 0, insert));

        assertTrue(result.problems().isEmpty());
        assertEquals(List.of("scene", "blur", "glow", "final"), ids(result.pipeline()));
        assertFalse(result.pipeline().node("blur").isEnabled());
    }

    @Test
    void insertStaysNextToNeighbourAnEarlierOverlayReplaced() {
        AvelGraphNode glow = screen("glow", List.of("scene"), "scene");
        AvelGraphNode sharperBlur = screen("blur", List.of(), "scene");
        AvelGraphOperation.Insert insert = new AvelGraphOperation.Insert(new AvelGraphPosition.Node("blur", AvelGraphOperation.Placement.BEFORE), glow, List.of());

        AvelGraphEditResult result = apply(edit("first", 0, new AvelGraphOperation.Replace(sharperBlur)), edit("second", 0, insert));

        assertTrue(result.problems().isEmpty());
        assertEquals(List.of("scene", "glow", "blur", "final"), ids(result.pipeline()));
        assertEquals(sharperBlur, result.pipeline().node("blur"));
    }

    @Test
    void insertAtAnchorFindsSegmentEdgesAndEmptySegments() {
        AvelGraphPipeline frame = pipeline(List.of(output(), color("scene")), scene("terrain", List.of(AvelGraphGeometry.TERRAIN_SOLID), AvelGraphAccess.color("scene")), screen("deferred", List.of("scene"), "scene"), scene("water", List.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT), AvelGraphAccess.color("scene")), screen("final", List.of("scene"), OUTPUT));
        List<AvelGraphEdit> edits = List.of(
                edit("mod", 0, new AvelGraphOperation.Insert(new AvelGraphPosition.Anchor(AvelGraphAnchor.TRANSLUCENT, AvelGraphOperation.Placement.BEFORE), screen("beforeWater", List.of("scene"), "scene"), List.of())),
                edit("mod", 0, new AvelGraphOperation.Insert(new AvelGraphPosition.Anchor(AvelGraphAnchor.HAND, AvelGraphOperation.Placement.AFTER), screen("afterHand", List.of("scene"), "scene"), List.of())),
                edit("mod", 0, new AvelGraphOperation.Insert(new AvelGraphPosition.Anchor(AvelGraphAnchor.REST, AvelGraphOperation.Placement.AFTER), screen("afterRest", List.of("scene"), "scene"), List.of())));

        AvelGraphEditResult result = AvelGraphEditor.apply(frame, edits, OVERWORLD);

        assertTrue(result.problems().isEmpty());
        assertEquals(List.of("terrain", "afterHand", "deferred", "beforeWater", "water", "afterRest", "final"), ids(result.pipeline()));
    }

    @Test
    void overlayConnectsToResourceItsInsertBringsInEitherOrder() {
        AvelGraphOperation.Insert insert = new AvelGraphOperation.Insert(new AvelGraphPosition.Anchor(AvelGraphAnchor.TRANSLUCENT, AvelGraphOperation.Placement.BEFORE), screen("sway", List.of(SWAY), "scene"), List.of(color(SWAY)));
        AvelGraphOperation.Connect connect = new AvelGraphOperation.Connect("terrain", AvelGraphAccess.color(SWAY));

        for (List<AvelGraphOperation> operations : List.of(List.<AvelGraphOperation>of(insert, connect), List.<AvelGraphOperation>of(connect, insert))) {
            AvelGraphEditResult result = AvelGraphEditor.apply(SCENE_FRAME, List.of(edit("builtin", 0, operations.get(0)), edit("builtin", 0, operations.get(1))), OVERWORLD);

            assertTrue(result.problems().isEmpty(), result.problems().toString());
            assertTrue(result.pipeline().node("terrain").accesses().contains(AvelGraphAccess.color(SWAY)));
            assertEquals(List.of("terrain", "sway", "final"), order(compile(result.pipeline())));
        }
    }

    @Test
    void higherPriorityOverlayConnectsToResourceOfLowerOne() {
        AvelGraphOperation.Insert insert = new AvelGraphOperation.Insert(new AvelGraphPosition.Anchor(AvelGraphAnchor.TRANSLUCENT, AvelGraphOperation.Placement.BEFORE), screen("sway", List.of("scene"), SWAY), List.of(color(SWAY)));
        AvelGraphOperation.Connect connect = new AvelGraphOperation.Connect("final", AvelGraphAccess.sampled(SWAY));

        AvelGraphEditResult result = AvelGraphEditor.apply(SCENE_FRAME, List.of(edit("mod", 5, connect), edit("builtin", 0, insert)), OVERWORLD);

        assertTrue(result.problems().isEmpty(), result.problems().toString());
        assertEquals(List.of("terrain", "sway", "final"), order(compile(result.pipeline())));
    }

    private static List<String> ids(AvelGraphPipeline pipeline) {
        List<String> ids = new ArrayList<>();
        for (AvelGraphNode node : pipeline.nodes()) ids.add(node.id());
        return ids;
    }

    @Test
    void insertWithConflictingResourceInvalid() {
        AvelGraphNode node = screen("extra", List.of(), "scene");

        AvelGraphEditResult result = apply(edit("mod", 0, new AvelGraphOperation.Insert(new AvelGraphPosition.Node("scene", AvelGraphOperation.Placement.BEFORE), node, List.of(color("scene").withFormat("RGBA8")))));

        assertEquals(AvelGraphEditProblem.Kind.INVALID, result.problems().get(0).kind());
        assertEquals(BASE, result.pipeline());
    }

    @Test
    void overlayBreakingCompilationSkippedWhole() {
        AvelGraphEdit dangling = edit("mod", 0, new AvelGraphOperation.Connect("final", AvelGraphAccess.of("scene", AvelGraphUsage.COPY_SOURCE)));

        AvelGraphEditResult result = apply(dangling, edit("mod", 0, new AvelGraphOperation.Disable("blur")), edit("player", 0, new AvelGraphOperation.SetParameter("STRENGTH", 1.5)));

        assertEquals(2, result.problems().size());
        assertEquals(AvelGraphEditProblem.Kind.INVALID, result.problems().get(0).kind());
        assertTrue(result.problems().get(0).message().contains("final"));
        assertTrue(result.pipeline().node("blur").isEnabled());
        assertEquals(1.5, result.pipeline().parameter("STRENGTH").value());
    }

    @Test
    void removeAndChangeResourceApply() {
        AvelGraphEditResult result = apply(edit("mod", 0, new AvelGraphOperation.Remove("blur")), edit("mod", 0, new AvelGraphOperation.ChangeResource(color("scene").withFormat("R11F_G11F_B10F"))));

        assertTrue(result.problems().isEmpty());
        assertEquals(null, result.pipeline().node("blur"));
        assertEquals("R11F_G11F_B10F", ((AvelGraphResource.Texture) result.pipeline().resource("scene")).format());
    }

    @Test
    void moveReordersNodeAndKeepsItsReplacement() {
        AvelGraphNode sharperBlur = screen("blur", List.of(), "scene");
        AvelGraphOperation.Move move = new AvelGraphOperation.Move("final", new AvelGraphPosition.Node("scene", AvelGraphOperation.Placement.AFTER));

        AvelGraphEditResult result = apply(edit("player", 0, new AvelGraphOperation.Replace(sharperBlur)), edit("player", 0, move));

        assertTrue(result.problems().isEmpty());
        assertEquals(List.of("scene", "final", "blur"), ids(result.pipeline()));
        assertEquals(sharperBlur, result.pipeline().node("blur"));
    }

    @Test
    void moveNextToItselfInvalidAndToMissingNodeStale() {
        AvelGraphEdit itself = edit("player", 0, new AvelGraphOperation.Move("blur", new AvelGraphPosition.Node("blur", AvelGraphOperation.Placement.AFTER)));
        AvelGraphEdit missing = edit("player", 0, new AvelGraphOperation.Move("final", new AvelGraphPosition.Node("bloom", AvelGraphOperation.Placement.BEFORE)));

        AvelGraphEditResult result = apply(itself, missing);

        assertEquals(List.of(new AvelGraphEditProblem(itself, AvelGraphEditProblem.Kind.INVALID, "node 'blur' cannot move next to itself"), new AvelGraphEditProblem(missing, AvelGraphEditProblem.Kind.STALE, "unknown node 'bloom'")), result.problems());
        assertEquals(List.of("scene", "blur", "final"), ids(result.pipeline()));
    }

    @Test
    void rebindKeepsBindingAndRunsAfterTheReplacementsWriter() {
        AvelGraphOperation.Insert merge = new AvelGraphOperation.Insert(new AvelGraphPosition.Node("blur", AvelGraphOperation.Placement.AFTER), screen("merge", List.of("scene"), "merged"), List.of(color("merged")));

        AvelGraphEditResult result = apply(edit("builtin", 0, new AvelGraphOperation.Rebind("final", "scene", "merged")), edit("builtin", 0, merge));

        assertTrue(result.problems().isEmpty(), result.problems().toString());
        AvelGraphAccess read = result.pipeline().node("final").accesses().get(0);
        assertEquals("merged", read.resource());
        assertEquals("scene", read.binding());
        AvelFramePlan plan = compile(result.pipeline());
        assertEquals("scene", AvelGraphFixtures.run(plan, "final").accesses().get(0).binding());
        assertTrue(order(plan).indexOf("merge") < order(plan).indexOf("final"));
    }

    @Test
    void rebindOfAResourceTheNodeNoLongerReadsStale() {
        AvelGraphEditResult result = AvelGraphEditor.apply(SCENE_FRAME, List.of(edit("mod", 0, new AvelGraphOperation.Rebind("terrain", "scene", OUTPUT))), OVERWORLD);

        assertEquals(AvelGraphEditProblem.Kind.STALE, result.problems().get(0).kind());
        assertEquals(SCENE_FRAME, result.pipeline());
    }

    @Test
    void rebindToAnotherSampleTypeInvalid() {
        AvelGraphOperation.Insert counts = new AvelGraphOperation.Insert(new AvelGraphPosition.Node("blur", AvelGraphOperation.Placement.AFTER), screen("count", List.of(), "counts"), List.of(color("counts").withFormat("R32UI")));

        AvelGraphEditResult result = apply(edit("mod", 0, counts), edit("mod", 0, new AvelGraphOperation.Rebind("final", "scene", "counts")));

        assertEquals(AvelGraphEditProblem.Kind.INVALID, result.problems().get(0).kind());
        assertEquals(BASE, result.pipeline());
    }

    @Test
    void changeOfMissingResourceStale() {
        AvelGraphEditResult result = apply(edit("mod", 0, new AvelGraphOperation.ChangeResource(color("gone"))));

        assertEquals(AvelGraphEditProblem.Kind.STALE, result.problems().get(0).kind());
    }

    @Test
    void liveEditFadesInAndOut() {
        AvelGraphLifetime lifetime = new AvelGraphLifetime(1000, 100, 200);

        assertEquals(0.0f, lifetime.weight(0, false, 0, 0));
        assertEquals(0.5f, lifetime.weight(0, false, 0, 50));
        assertEquals(1.0f, lifetime.weight(0, false, 0, 500));
        assertEquals(0.5f, lifetime.weight(0, false, 0, 900));
        assertEquals(0.0f, lifetime.weight(0, false, 0, 1000));
        assertEquals(0.5f, lifetime.weight(0, true, 300, 400));
        assertEquals(1.0f, AvelGraphLifetime.PERMANENT.weight(0, false, 0, Long.MAX_VALUE - 1));
    }

    @Test
    void structuralLiveEditBumpsGenerationUntilExpiry() {
        AvelFramePlan plan = compile(BASE);
        AvelGraphLiveEdits live = new AvelGraphLiveEdits();
        AvelGraphEdit disable = edit("mod", 0, new AvelGraphOperation.Disable("blur"));
        live.put(disable, new AvelGraphLifetime(1000, 0, 0), 0);

        assertTrue(live.beginFrame(plan, 0));
        assertEquals(List.of(disable), live.edits());
        assertFalse(live.beginFrame(plan, 500));
        assertTrue(live.beginFrame(plan, 1000));
        assertTrue(live.edits().isEmpty());
        assertEquals(2, live.generation());
    }

    @Test
    void releaseEndsPermanentEdit() {
        AvelFramePlan plan = compile(BASE);
        AvelGraphLiveEdits live = new AvelGraphLiveEdits();
        live.put(edit("mod", 0, new AvelGraphOperation.Disable("blur")), AvelGraphLifetime.PERMANENT, 0);
        live.beginFrame(plan, 0);

        live.release("mod", 10);

        assertTrue(live.beginFrame(plan, 10));
        assertTrue(live.edits().isEmpty());
    }

    @Test
    void liveParametersBlendInPrecedenceOrder() {
        AvelGraphPipeline pipeline = BASE.withParameters(List.of(AvelGraphParameter.of("EXPOSURE", AvelGraphParameter.Type.FLOAT, 0.0, 4.0, 1.0, true), AvelGraphParameter.toggle("NIGHT", false, true), AvelGraphParameter.toggle("BLOOM", true, false)));
        AvelFramePlan plan = compile(pipeline);
        AvelPlanState state = plan.newState();
        AvelGraphLiveEdits live = new AvelGraphLiveEdits();
        live.put(edit("high", 5, new AvelGraphOperation.SetParameter("EXPOSURE", 3.0)), new AvelGraphLifetime(0, 100, 0), 0);
        live.put(edit("low", 0, new AvelGraphOperation.SetParameter("EXPOSURE", 9.0)), AvelGraphLifetime.PERMANENT, 0);
        live.put(edit("low", 0, new AvelGraphOperation.SetParameter("NIGHT", 1.0)), new AvelGraphLifetime(0, 100, 0), 0);

        assertFalse(live.beginFrame(plan, 50));
        live.writeParameters(plan, state, 50);

        assertEquals(3.5f, state.parameters()[plan.parameterIndex("EXPOSURE")], 1.0e-6f);
        assertEquals(1.0f, state.parameters()[plan.parameterIndex("NIGHT")]);
    }
}

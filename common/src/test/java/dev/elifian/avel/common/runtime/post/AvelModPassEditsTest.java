package dev.elifian.avel.common.runtime.post;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.control.AvelOverride;
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.baseline.graph.AvelStubExecutor;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditResult;
import dev.elifian.avel.common.graph.AvelGraphEditor;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraph;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelIrisRuntimeFacts;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphLoader;
import dev.elifian.avel.common.pack.graph.AvelPassStages;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl;
import dev.elifian.avel.common.runtime.control.override.AvelOverrideClock;
import dev.elifian.avel.common.runtime.effect.AvelBuiltinGraph;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Translates program control state of a classic pack (deferred, composite, composite1, final) into graph edits, applies
 * them over the built-in overlay of a spatially upscaled frame and reads the order the compiled plan runs.
 */
final class AvelModPassEditsTest {
    private static final int MAX_GLSL_VERSION = 460;
    private static final String OWNER = "testmod";
    private static final String SCREEN_VERTEX = """
            #version 120
            varying vec2 position;
            void main() {
                gl_Position = ftransform();
                position = gl_MultiTexCoord0.xy;
            }
            """;
    private static final String GEOMETRY_VERTEX = """
            #version 120
            varying vec2 texcoord;
            void main() {
                gl_Position = ftransform();
                texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
            }
            """;
    private static final String TINT = """
            #version 120
            uniform sampler2D colortex0;
            varying vec2 position;
            void main() {
                gl_FragData[0] = texture2D(colortex0, position) * 0.5;
            }
            """;
    private static final String SCREEN = """
            #version 120
            uniform sampler2D avel_screen;
            varying vec2 position;
            void main() {
                gl_FragColor = texture2D(avel_screen, position);
            }
            """;
    private static final String COMPUTE = """
            #version 430
            layout(local_size_x = 1) in;
            layout(rgba8) uniform image2D colorimg0;
            void main() {
                imageStore(colorimg0, ivec2(gl_GlobalInvocationID.xy), vec4(1.0));
            }
            """;
    private static final String DEPTH_COMPUTE = """
            #version 430
            layout(local_size_x = 1) in;
            uniform sampler2D depthtex1;
            layout(std430, binding = 0) buffer Depths { float depth; };
            void main() {
                depth = texelFetch(depthtex1, ivec2(0), 0).r;
            }
            """;
    private static final String NATIVE_DIMENSION = "minecraft:overworld";
    private static final String NATIVE_PACK = """
            target sceneTex : RGBA16F;
            target litTex : RGBA16F;
            pass terrain draws(terrain_solid) {
                vertex { position = vertex.position; }
                fragment { sceneTex = vec4(1.0); }
            }
            pass mobs draws(entities, translucent_entities) {
                vertex { position = vertex.position; }
                fragment { sceneTex = vec4(0.2); }
            }
            pass shade {
                fragment { litTex = texture(sceneTex, screen.uv) * texture(depthtex0, screen.uv).r; }
            }
            pass final {
                fragment { screen.color = texture(litTex, screen.uv); }
            }
            """;

    @TempDir
    Path packDirectory;

    private final AvelProgramControlImpl control = new AvelProgramControlImpl(new AvelOverrideClock(() -> 0L));
    private AvelIrisGraph graph;
    private AvelIrisRuntimeFacts facts;
    private AvelBuiltinGraph.Overlay overlay;

    @BeforeEach
    void importPack() throws Exception {
        writePack();
        AvelPack pack;
        try (AvelPackSource source = AvelPackLoader.open(this.packDirectory)) {
            pack = AvelPackLoader.load(source, Map.of(), null);
        }
        this.facts = AvelStubExecutor.irisFacts(pack, AvelGbufferLayout.defaults(), MAX_GLSL_VERSION);
        this.graph = AvelIrisGraphImporter.importPack(pack, AvelDimension.OVERWORLD, this.facts);
        AvelBuiltinGraph.Settings settings = new AvelBuiltinGraph.Settings(AvelBuiltinGraph.Upscale.SPATIAL, true, false, false);
        this.overlay = AvelBuiltinGraph.edits(this.graph.pipeline(), AvelBuiltinGraph.Points.iris(this.graph), settings);
    }

    @Test
    void replacementSwitchesTheStepOffAndRunsInItsPlace() {
        this.control.replace(AvelOverride.of(OWNER), "composite", AvelModPass.fullscreen("testmod:tint", TINT, 0));
        Applied applied = apply();
        List<String> runs = applied.runs();
        assertFalse(runs.contains(firstNode("composite")), "the replaced step is off: " + runs);
        assertTrue(applied.pipeline().node(firstNode("composite")) != null, "the replaced step stays in the graph for passes placed around it");
        int replacement = runs.indexOf("mod:testmod:tint");
        assertTrue(runs.indexOf(lastNode("deferred")) < replacement && replacement < runs.indexOf(firstNode("composite1")), "replacement runs where composite ran: " + runs);
        assertTrue(writes(applied.pipeline().node("mod:testmod:tint"), AvelIrisGraphImporter.colorTarget(0)), "the replacement writes its draw buffer");
        assertEquals(OWNER, ownerOf(applied.translation(), "mod:testmod:tint"), "the mod owns its edits");
    }

    @Test
    void insertionsRunAtTheirPointsInInsertionOrder() {
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.before(AvelStage.COMPOSITE, "composite1"), AvelModPass.fullscreen("testmod:first", TINT, 0));
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.before(AvelStage.COMPOSITE, "composite1"), AvelModPass.fullscreen("testmod:second", TINT, 0));
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.after(AvelStage.DEFERRED, "deferred"), AvelModPass.fullscreen("testmod:deferred", TINT, 0));
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.stageEnd(AvelStage.FINAL), AvelModPass.screen("testmod:vignette", SCREEN));
        List<String> runs = apply().runs();
        int composite = runs.indexOf(lastNode("composite"));
        int composite1 = runs.indexOf(firstNode("composite1"));
        int first = runs.indexOf("mod:testmod:first");
        int second = runs.indexOf("mod:testmod:second");
        assertTrue(composite < first && first < second && second < composite1, "two passes at one point in insertion order before composite1: " + runs);
        int deferredPass = runs.indexOf("mod:testmod:deferred");
        assertTrue(runs.indexOf(lastNode("deferred")) < deferredPass && deferredPass < runs.indexOf(firstNode("composite")), "after deferred: " + runs);
        int screen = runs.indexOf("mod:testmod:vignette");
        assertEquals(runs.indexOf(AvelBuiltinGraph.EXPOSURE_BRIGHTEN) + 1, runs.indexOf("mod:testmod:vignette:screen"), "a pass after final follows the overlays and copies the output first: " + runs);
        assertEquals(runs.indexOf("mod:testmod:vignette:screen") + 1, screen, runs.toString());
        assertEquals(screen + 1, runs.indexOf(AvelBuiltinGraph.POST_STACK), "the post stack stays last: " + runs);
    }

    @Test
    void disabledProgramDoesNotRun() {
        this.control.setEnabled(AvelOverride.of(OWNER), "composite1", false);
        Applied applied = apply();
        assertFalse(applied.runs().contains(firstNode("composite1")), applied.runs().toString());
        assertTrue(applied.runs().contains(firstNode("composite")), applied.runs().toString());
        assertEquals(AvelModPassEdits.CONTROL_OWNER, ownerOf(applied.translation(), firstNode("composite1")), "the disable belongs to program control");
    }

    @Test
    void callbackRunsAsAPinnedEffectOverEveryColorTarget() {
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.after(AvelStage.COMPOSITE, "composite"), AvelModPass.callback("testmod:probe", context -> {
        }));
        Applied applied = apply();
        AvelModPassEdits.Callback callback = applied.translation().callbacks().get("mod:testmod:probe");
        assertEquals(AvelStage.COMPOSITE, callback.stage(), "the callback reports its stage");
        assertEquals("testmod:probe", callback.active().pass().id());
        int probe = applied.runs().indexOf("mod:testmod:probe");
        assertTrue(applied.runs().indexOf(lastNode("composite")) < probe && probe < applied.runs().indexOf(firstNode("composite1")), "a callback that writes nothing the graph reads still runs: " + applied.runs());
        AvelGraphNode node = applied.pipeline().node("mod:testmod:probe");
        assertEquals(new AvelGraphWork.External("mod:testmod:probe"), node.work());
        assertTrue(node.accesses().contains(AvelGraphAccess.of(AvelIrisGraphImporter.colorTarget(0), AvelGraphUsage.STORAGE_READ_WRITE)), "the callback may write colortex0: " + node.accesses());
    }

    @Test
    void disabledFinalPresentsTheSceneColorIntoTheUpscalerInput() {
        this.control.setEnabled(AvelOverride.of(OWNER), "final", false);
        Applied applied = apply();
        AvelGraphNode finalNode = applied.pipeline().node(this.overlay.finalNode());
        assertEquals(AvelGraphWork.COPY, finalNode.work(), "a disabled final copies the scene color");
        assertEquals(List.of(AvelGraphAccess.of(AvelIrisGraphImporter.colorTarget(0), AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(AvelBuiltinGraph.UPSCALE_INPUT, AvelGraphUsage.COPY_TARGET)), finalNode.accesses());
        assertUpscalerFollows(applied);
    }

    @Test
    void fullscreenFinalReplacementDrawsIntoTheUpscalerInput() {
        this.control.replace(AvelOverride.of(OWNER), "final", AvelModPass.fullscreen("testmod:final", TINT, 0));
        Applied applied = apply();
        AvelGraphNode finalNode = applied.pipeline().node(this.overlay.finalNode());
        assertEquals(AvelGraphWork.Fullscreen.class, finalNode.work().getClass());
        assertEquals(AvelModPassEdits.SHADER_PREFIX + "testmod:final", ((AvelGraphWork.Fullscreen) finalNode.work()).shader().program(), "the final node runs the mod program");
        assertTrue(writes(finalNode, AvelBuiltinGraph.UPSCALE_INPUT), "the replacement keeps the upscale redirect: " + finalNode.accesses());
        assertFalse(writes(finalNode, AvelHostGraphIds.OUTPUT), "the replacement leaves the output to the upscaler: " + finalNode.accesses());
        assertUpscalerFollows(applied);
    }

    @Test
    void screenFinalReplacementDrawsOverTheUpscaledImage() {
        this.control.replace(AvelOverride.of(OWNER), "final", AvelModPass.screen("testmod:final", SCREEN));
        Applied applied = apply();
        AvelGraphNode finalNode = applied.pipeline().node(this.overlay.finalNode());
        assertTrue(writes(finalNode, AvelBuiltinGraph.UPSCALE_INPUT), "the scene color still goes through the upscaler: " + finalNode.accesses());
        List<String> runs = applied.runs();
        assertEquals(runs.indexOf(AvelBuiltinGraph.FSR) + 1, runs.indexOf("mod:testmod:final:screen"), "the screen pass draws over the presented image: " + runs);
        assertTrue(writes(applied.pipeline().node("mod:testmod:final"), AvelHostGraphIds.OUTPUT));
        assertUpscalerFollows(applied);
    }

    @Test
    void computeFinalReplacementRunsBeforeTheSceneColorIsPresented() {
        this.control.replace(AvelOverride.of(OWNER), "final", AvelModPass.compute("testmod:final", COMPUTE, 1, 1, 1));
        Applied applied = apply();
        List<String> runs = applied.runs();
        assertEquals(runs.indexOf(this.overlay.finalNode()) - 1, runs.indexOf("mod:testmod:final"), "a compute pass whose writes the graph does not see still runs: " + runs);
        assertTrue(writes(applied.pipeline().node(this.overlay.finalNode()), AvelBuiltinGraph.UPSCALE_INPUT));
        assertUpscalerFollows(applied);
    }

    @Test
    void passesOfModsFindTheirPlaceInANativePack() {
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.stageEnd(AvelStage.FINAL), AvelModPass.screen("testmod:screen", SCREEN));
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.before(AvelStage.COMPOSITE, "shade"), AvelModPass.compute("testmod:before_shade", DEPTH_COMPUTE, 1, 1, 1));
        this.control.setEnabled(AvelOverride.of(OWNER), "mobs", false);
        Applied applied = applyNative();
        List<String> runs = applied.runs();
        assertEquals(List.of(), applied.problems());
        assertEquals(List.of("terrain", "mod:testmod:before_shade", "shade", "final"), runs.stream().filter(id -> !id.startsWith("avel:")).toList().subList(0, 4), "both parts of the disabled pass are off: " + runs);
        assertTrue(runs.indexOf("final") < runs.indexOf("mod:testmod:screen"), "a screen pass at the end of the frame draws over the pack: " + runs);
        assertTrue(applied.pipeline().node("mod:testmod:before_shade").accesses().stream().anyMatch(access -> access.resource().equals(AvelHostGraphIds.MAIN_DEPTH) && access.binding().equals(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS)), "a depth copy the pack does not keep reads the main depth");
    }

    @Test
    void aPassOverColorBuffersIsReportedInANativePack() {
        this.control.insert(AvelOverride.of(OWNER), AvelPassPoint.stageStart(AvelStage.COMPOSITE), AvelModPass.fullscreen("testmod:tint", TINT, 0));
        Applied applied = applyNative();
        assertEquals(1, applied.problems().size(), applied.problems().toString());
        assertTrue(applied.problems().get(0).toString().contains("colortex0"), applied.problems().toString());
        assertTrue(applied.runs().contains("final"), "the pack still draws");
    }

    private void assertUpscalerFollows(Applied applied) {
        List<String> runs = applied.runs();
        assertEquals(runs.indexOf(this.overlay.finalNode()) + 1, runs.indexOf(AvelBuiltinGraph.FSR), "FSR upscales right after the final node: " + runs);
        assertTrue(applied.pipeline().node(AvelBuiltinGraph.FSR).accesses().contains(AvelGraphAccess.sampled(AvelBuiltinGraph.UPSCALE_INPUT)));
    }

    private Applied apply() {
        Applied applied = apply(this.graph.pipeline(), this.graph.stages(), AvelDimension.OVERWORLD, this.overlay);
        assertEquals(List.of(), applied.problems());
        return applied;
    }

    private Applied apply(AvelGraphPipeline pipeline, AvelPassStages stages, AvelDimension dimension, AvelBuiltinGraph.Overlay overlay) {
        this.control.beginFrame();
        AvelModPassEdits.Translation translation = AvelModPassEdits.translate(pipeline, stages, this.facts, dimension, overlay, this.control.disabledPrograms(), this.control.replacements(), this.control.insertions(), List.of());
        List<AvelGraphEdit> edits = new ArrayList<>(overlay.edits());
        edits.addAll(translation.edits());
        AvelGraphEditResult result = AvelGraphEditor.apply(pipeline, edits, dimension.folder());
        AvelFramePlan plan = AvelGraphCompiler.compile(result.pipeline(), dimension.folder());
        List<String> runs = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run) runs.add(run.node().id());
        }
        return new Applied(translation, result.pipeline(), result.problems(), runs);
    }

    private Applied applyNative() {
        AvelShaderSession.Result checked = new AvelShaderSession(Map.of("main.avsl", NATIVE_PACK, AvelHostPrelude.PATH, AvelTestPrelude.text())::get, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null))).check("main.avsl");
        assertEquals(List.of(), checked.problems());
        AvelGraphPipeline pipeline = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checked, Map.of(), NATIVE_DIMENSION).pipeline();
        AvelBuiltinGraph.Overlay overlay = AvelBuiltinGraph.edits(pipeline, AvelBuiltinGraph.Points.nativeGraph(), new AvelBuiltinGraph.Settings(AvelBuiltinGraph.Upscale.NONE, true, false, false));
        return apply(pipeline, AvelPassStages.ofNative(pipeline, overlay.finalNode()), new AvelDimension(NATIVE_DIMENSION), overlay);
    }

    private record Applied(AvelModPassEdits.Translation translation, AvelGraphPipeline pipeline, List<?> problems, List<String> runs) {
    }

    private String firstNode(String program) {
        return step(program).first();
    }

    private String lastNode(String program) {
        return step(program).last();
    }

    private AvelPassStages.Step step(String program) {
        for (AvelPassStages.Stage stage : this.graph.stages().byStage().values()) {
            for (AvelPassStages.Step step : stage.steps()) {
                if (step.name().equals(program)) return step;
            }
        }
        throw new IllegalArgumentException("The pack has no " + program);
    }

    /** Owner of the edit that inserts or disables node. */
    private static String ownerOf(AvelModPassEdits.Translation translation, String node) {
        for (AvelGraphEdit edit : translation.edits()) {
            if (edit.operation() instanceof AvelGraphOperation.Insert insert && insert.node().id().equals(node)) return edit.owner();
            if (edit.operation() instanceof AvelGraphOperation.Disable disable && disable.node().equals(node)) return edit.owner();
        }
        throw new IllegalArgumentException("No edit touches " + node);
    }

    private static boolean writes(AvelGraphNode node, String resource) {
        for (AvelGraphAccess access : node.accesses()) {
            if (access.resource().equals(resource) && access.usage().writes()) return true;
        }
        return false;
    }

    private void write(String path, String text) throws IOException {
        Path file = this.packDirectory.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void writePack() throws IOException {
        write("gbuffers_textured.vsh", GEOMETRY_VERTEX);
        write("gbuffers_textured.fsh", """
                #version 120
                uniform sampler2D texture;
                varying vec2 texcoord;
                void main() {
                /* DRAWBUFFERS:0 */
                    gl_FragData[0] = texture2D(texture, texcoord);
                }
                """);
        for (String program : List.of("deferred", "composite", "composite1")) {
            write(program + ".vsh", SCREEN_VERTEX);
            write(program + ".fsh", """
                    #version 120
                    uniform sampler2D colortex0;
                    varying vec2 position;
                    void main() {
                    /* DRAWBUFFERS:0 */
                        gl_FragData[0] = texture2D(colortex0, position) * 0.9;
                    }
                    """);
        }
        write("final.vsh", SCREEN_VERTEX);
        write("final.fsh", """
                #version 120
                uniform sampler2D colortex0;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(colortex0, position);
                }
                """);
    }
}

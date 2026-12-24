package dev.elifian.avel.common.runtime.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.baseline.graph.AvelStubExecutor;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphEditResult;
import dev.elifian.avel.common.graph.AvelGraphEditor;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraph;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphLoader;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Applies the built-in overlay for every settings combination to classic packs and to the native example and checks
 * the plan against {@code AvelFrameScheduler} and {@code AvelPassChains.runFinal}: the merge before the deferred
 * group, the centre depth read then the merge before the composite group, and after the final pass the upscaler, the
 * sky tint, the sky composite, the two exposure overlays and the post stack, each behind its flag.
 */
final class AvelBuiltinGraphTest {
    private static final int MAX_GLSL_VERSION = 460;
    private static final String NATIVE_DIMENSION = "minecraft:overworld";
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

    @TempDir
    Path classic;

    @Test
    void classicPackWithFinalProgram() throws Exception {
        writeClassicPack(true);
        checkIrisPack();
    }

    @Test
    void classicPackPresentingTheSceneColor() throws Exception {
        writeClassicPack(false);
        checkIrisPack();
    }

    @Test
    void nativeExamplePack() {
        AvelShaderSession session = new AvelShaderSession(AvelBuiltinGraphTest::nativeResource, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel")));
        AvelShaderSession.Result checked = session.check("pack.avsl");
        assertEquals(List.of(), checked.problems());
        AvelGraphPipeline pipeline = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checked, Map.of(), NATIVE_DIMENSION).pipeline();
        for (AvelBuiltinGraph.Settings settings : allSettings()) {
            List<String> runs = check(pipeline, AvelBuiltinGraph.Points.nativeGraph(), settings, NATIVE_DIMENSION);
            int lastHandDraw = lastCameraDraw(pipeline, runs, AvelGraphAnchor.HAND);
            int lastDraw = lastCameraDraw(pipeline, runs, AvelGraphAnchor.REST);
            if (settings.mergesSceneDepth()) {
                assertTrue(runs.indexOf(AvelBuiltinGraph.DEFERRED_SCENE_DEPTH_MERGE) > lastHandDraw, settings + ": deferred merge before the hand");
                assertTrue(runs.indexOf(AvelBuiltinGraph.SCENE_DEPTH_MERGE) > lastDraw, settings + ": merge before the last draw");
            }
            if (settings.readsCenterDepth()) assertTrue(runs.indexOf(AvelBuiltinGraph.CENTER_DEPTH) > lastDraw, settings + ": centre depth before the last draw");
        }
    }

    /** A native pack that never samples the depth without translucents has no snapshot of it; the upscaler brings its own. */
    @Test
    void nativePackWithoutDepthReadsUpscales() {
        String source = "target sceneTex : RGBA16F clear(0.0, 0.0, 0.0, 1.0);\npass textured draws(default) {\n    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }\n    fragment { sceneTex = vec4(1.0); }\n}\npass final {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";
        AvelShaderSession session = new AvelShaderSession(path -> path.equals("plain.avsl") ? source : nativeResource(path), List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel")));
        AvelShaderSession.Result checked = session.check("plain.avsl");
        assertEquals(List.of(), checked.problems());
        AvelGraphPipeline pipeline = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checked, Map.of(), NATIVE_DIMENSION).pipeline();
        assertNull(pipeline.resource(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS));
        for (AvelBuiltinGraph.Settings settings : allSettings()) check(pipeline, AvelBuiltinGraph.Points.nativeGraph(), settings, NATIVE_DIMENSION);
    }

    private void checkIrisPack() throws Exception {
        AvelPack pack;
        try (AvelPackSource source = AvelPackLoader.open(this.classic)) {
            pack = AvelPackLoader.load(source, Map.of(), null);
        }
        AvelDimension dimension = AvelDimension.OVERWORLD;
        AvelIrisGraph graph = AvelIrisGraphImporter.importPack(pack, dimension, AvelStubExecutor.irisFacts(pack, AvelGbufferLayout.defaults(), MAX_GLSL_VERSION));
        String deferred = graph.stages().byStage().get(AvelStage.DEFERRED).steps().get(0).first();
        String composite = graph.stages().byStage().get(AvelStage.COMPOSITE).steps().get(0).first();
        for (AvelBuiltinGraph.Settings settings : allSettings()) {
            List<String> runs = check(graph.pipeline(), AvelBuiltinGraph.Points.iris(graph), settings, dimension.folder());
            int deferredIndex = runs.indexOf(deferred);
            int compositeIndex = runs.indexOf(composite);
            if (settings.mergesSceneDepth()) {
                int merge = runs.indexOf(AvelBuiltinGraph.DEFERRED_SCENE_DEPTH_MERGE);
                assertTrue(runs.indexOf("copy:" + AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS) < merge && merge < deferredIndex, settings + ": deferred merge " + runs);
                assertEquals(compositeIndex - 1, runs.indexOf(AvelBuiltinGraph.SCENE_DEPTH_MERGE), settings + ": merge " + runs);
            }
            if (settings.readsCenterDepth()) {
                int expected = compositeIndex - (settings.mergesSceneDepth() ? 2 : 1);
                assertEquals(expected, runs.indexOf(AvelBuiltinGraph.CENTER_DEPTH), settings + ": centre depth " + runs);
            }
        }
    }

    /** Applies and compiles the overlay; returns the ids of the nodes the plan runs. */
    private static List<String> check(AvelGraphPipeline pipeline, AvelBuiltinGraph.Points points, AvelBuiltinGraph.Settings settings, String dimension) {
        AvelBuiltinGraph.Overlay overlay = AvelBuiltinGraph.edits(pipeline, points, settings);
        AvelGraphEditResult result = AvelGraphEditor.apply(pipeline, overlay.edits(), dimension);
        assertEquals(List.of(), result.problems(), settings.toString());
        AvelFramePlan plan = AvelGraphCompiler.compile(result.pipeline(), dimension);
        List<String> runs = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run) runs.add(run.node().id());
        }
        assertEquals(expectedFinal(overlay.finalNode(), settings), runs.subList(runs.indexOf(overlay.finalNode()), runs.size()), settings.toString());
        if (settings.upscale() == AvelBuiltinGraph.Upscale.TEMPORAL) assertTrue(runs.contains("copy:" + AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS), settings + ": the upscaler reads the depth without translucents " + runs);
        assertEquals(expectedFinalTarget(settings), overlay.finalTarget(), settings.toString());
        assertTrue(writes(result.pipeline().node(overlay.finalNode()), overlay.finalTarget()), settings + ": final writes " + overlay.finalTarget());
        assertEquals(new AvelGraphCondition.Flag(AvelBuiltinGraph.SKY_COMPOSITE_FLAG), result.pipeline().node(AvelBuiltinGraph.SKY_COMPOSITE).condition());
        assertEquals(new AvelGraphCondition.Flag(AvelBuiltinGraph.EXPOSURE_DARKEN_FLAG), result.pipeline().node(AvelBuiltinGraph.EXPOSURE_DARKEN).condition());
        assertEquals(new AvelGraphCondition.Flag(AvelBuiltinGraph.EXPOSURE_BRIGHTEN_FLAG), result.pipeline().node(AvelBuiltinGraph.EXPOSURE_BRIGHTEN).condition());
        assertEquals(new AvelGraphCondition.Not(new AvelGraphCondition.Flag(AvelBuiltinGraph.VIEW_FRAME)), result.pipeline().node(AvelBuiltinGraph.POST_STACK).condition());
        if (!settings.appliesSkyColor()) assertEquals(new AvelGraphCondition.Flag(AvelBuiltinGraph.SKY_TINT_FLAG), result.pipeline().node(AvelBuiltinGraph.SKY_TINT).condition());
        return runs;
    }

    /** {@code AvelPassChains.runFinal}: final pass, upscaler, {@code AvelFinalOverlays.drawOverMainTarget}, post stack. */
    private static List<String> expectedFinal(String finalNode, AvelBuiltinGraph.Settings settings) {
        List<String> expected = new ArrayList<>();
        expected.add(finalNode);
        if (settings.upscale() == AvelBuiltinGraph.Upscale.SPATIAL) expected.add(AvelBuiltinGraph.FSR);
        if (settings.upscale() == AvelBuiltinGraph.Upscale.TEMPORAL) expected.add(AvelBuiltinGraph.TEMPORAL);
        if (!settings.appliesSkyColor()) expected.add(AvelBuiltinGraph.SKY_TINT);
        expected.add(AvelBuiltinGraph.SKY_COMPOSITE);
        expected.add(AvelBuiltinGraph.EXPOSURE_DARKEN);
        expected.add(AvelBuiltinGraph.EXPOSURE_BRIGHTEN);
        expected.add(AvelBuiltinGraph.POST_STACK);
        return expected;
    }

    private static String expectedFinalTarget(AvelBuiltinGraph.Settings settings) {
        return settings.upscale() == AvelBuiltinGraph.Upscale.NONE ? AvelHostGraphIds.OUTPUT : AvelBuiltinGraph.UPSCALE_INPUT;
    }

    private static boolean writes(AvelGraphNode node, String resource) {
        for (AvelGraphAccess access : node.accesses()) {
            if (access.resource().equals(resource) && access.usage().writes()) return true;
        }
        return false;
    }

    private static List<AvelBuiltinGraph.Settings> allSettings() {
        List<AvelBuiltinGraph.Settings> settings = new ArrayList<>();
        for (AvelBuiltinGraph.Upscale upscale : AvelBuiltinGraph.Upscale.values()) {
            for (int mask = 0; mask < 8; mask++) settings.add(new AvelBuiltinGraph.Settings(upscale, (mask & 1) != 0, (mask & 2) != 0, (mask & 4) != 0));
        }
        return settings;
    }

    /** Plan index of the last camera draw at or before the anchor's segment. */
    private static int lastCameraDraw(AvelGraphPipeline pipeline, List<String> runs, AvelGraphAnchor anchor) {
        int last = -1;
        for (int i = 0; i < runs.size(); i++) {
            AvelGraphNode node = pipeline.node(runs.get(i));
            if (node == null || !(node.work() instanceof AvelGraphWork.SceneDraw draw) || draw.view().equals(AvelHostGraphIds.SHADOW)) continue;
            if (draw.filter().first().anchor().ordinal() <= anchor.ordinal()) last = i;
        }
        return last;
    }

    private static String nativeResource(String path) {
        if (path.equals(AvelHostPrelude.PATH)) return AvelTestPrelude.text();
        String name = path.equals("@avel/avel.avsl") ? "/assets/avel/avelsl/avel.avsl" : "/avelsl/pack/" + path;
        try (InputStream stream = AvelBuiltinGraphTest.class.getResourceAsStream(name)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void write(String path, String text) throws IOException {
        Path file = this.classic.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void writeClassicPack(boolean hasFinal) throws IOException {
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
        write("shadow.vsh", GEOMETRY_VERTEX);
        write("shadow.fsh", """
                #version 120
                uniform sampler2D texture;
                varying vec2 texcoord;
                void main() {
                    gl_FragData[0] = texture2D(texture, texcoord);
                }
                """);
        write("deferred.vsh", SCREEN_VERTEX);
        write("deferred.fsh", """
                #version 120
                uniform sampler2D colortex0;
                uniform sampler2D depthtex1;
                uniform sampler2D shadowtex0;
                varying vec2 position;
                void main() {
                /* DRAWBUFFERS:0 */
                    gl_FragData[0] = texture2D(colortex0, position) * texture2D(shadowtex0, position).r * texture2D(depthtex1, position).r;
                }
                """);
        write("composite.vsh", SCREEN_VERTEX);
        write("composite.fsh", """
                #version 120
                uniform sampler2D colortex0;
                uniform sampler2D depthtex0;
                varying vec2 position;
                void main() {
                /* DRAWBUFFERS:0 */
                    gl_FragData[0] = texture2D(colortex0, position) * texture2D(depthtex0, position).r;
                }
                """);
        if (!hasFinal) return;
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

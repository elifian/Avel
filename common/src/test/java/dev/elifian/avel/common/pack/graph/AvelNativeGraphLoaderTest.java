package dev.elifian.avel.common.pack.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphParameter;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanDiff;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Profile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class AvelNativeGraphLoaderTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final List<String> DIMENSIONS = List.of(OVERWORLD, "minecraft:the_nether", "minecraft:the_end");
    /** {@code examples/Avel} and {@code examples/AvelReference}, by their test resource folders. */
    private static final List<String> EXAMPLE_PACKS = List.of("pack", "reference");
    private static final String TERRAIN = "pass terrain draws(terrain_solid, terrain_cutout_mipped, terrain_cutout) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(1.0); }\n}\n";
    private static final String FINAL = "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";

    @TempDir
    Path directory;

    private static AvelShaderSession.Result check(String... files) {
        Map<String, String> sources = new HashMap<>();
        for (int i = 0; i < files.length; i += 2) sources.put(files[i], files[i + 1]);
        AvelShaderSession session = new AvelShaderSession(path -> sources.getOrDefault(path, resource(path)), List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel")));
        AvelShaderSession.Result result = session.check("main.avsl");
        assertEquals(List.of(), describe(result.problems()));
        return result;
    }

    private static String resource(String path) {
        return resource("pack", path);
    }

    /** A module of the example pack in {@code examples/}, which the build copies to {@code avelsl/<pack>/}. */
    private static String resource(String pack, String path) {
        if (path.equals(AvelHostPrelude.PATH)) return AvelTestPrelude.text();
        String name = path.equals("@avel/avel.avsl") ? "/assets/avel/avelsl/avel.avsl" : "/avelsl/" + pack + "/" + path;
        try (InputStream stream = AvelNativeGraphLoaderTest.class.getResourceAsStream(name)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static AvelNativeGraph load(String source) {
        return new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(check("main.avsl", source), Map.of(), OVERWORLD);
    }

    private static List<String> failures(String source) {
        return failures(AvelShaderTarget.GLSL_450, check("main.avsl", source));
    }

    private static List<String> failures(AvelShaderTarget target, AvelShaderSession.Result checked) {
        AvelNativeGraphException exception = assertThrows(AvelNativeGraphException.class, () -> new AvelNativeGraphLoader(target).load(checked, Map.of(), OVERWORLD));
        return describe(exception.problems());
    }

    private static List<String> describe(List<AvelShaderProblem> problems) {
        List<String> lines = new ArrayList<>();
        for (AvelShaderProblem problem : problems) lines.add(problem.location() + ": " + problem.message());
        return lines;
    }

    private static AvelGraphNode node(AvelNativeGraph graph, String id) {
        for (AvelGraphNode node : graph.pipeline().nodes()) {
            if (node.id().equals(id)) return node;
        }
        throw new AssertionError("no node " + id + " in " + ids(graph));
    }

    private static List<String> ids(AvelNativeGraph graph) {
        List<String> ids = new ArrayList<>();
        for (AvelGraphNode node : graph.pipeline().nodes()) ids.add(node.id());
        return ids;
    }

    private static List<String> planned(AvelNativeGraph graph) {
        List<String> ids = new ArrayList<>();
        for (AvelPlanStep step : graph.plan().steps()) {
            if (step instanceof AvelPlanStep.Run run) ids.add(run.node().id());
        }
        return ids;
    }

    private static AvelGraphResource resource(AvelNativeGraph graph, String id) {
        for (AvelGraphResource resource : graph.pipeline().resources()) {
            if (resource.id().equals(id)) return resource;
        }
        throw new AssertionError("no resource " + id);
    }

    @Test
    void passesBecomeNodesOfTheirKindInFileOrder() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\nimage counts : R32UI size(64, 64);\n" + TERRAIN
                + "pass shade draws(entities) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n"
                + "pass count groups(4, 2) {\n    compute(8, 8) { imageStore(counts, ivec2(compute.id.xy), uvec4(1u)); }\n}\n"
                + "pass tint {\n    fragment { sceneTex = texture(sceneTex, screen.uv) * vec4(float(imageLoad(counts, ivec2(0)).r)); }\n}\n" + FINAL);
        assertEquals(List.of("terrain", "shade", "count", "tint", "final"), ids(graph));
        AvelGraphWork.SceneDraw terrain = (AvelGraphWork.SceneDraw) node(graph, "terrain").work();
        assertEquals(AvelHostGraphIds.CAMERA, terrain.view());
        assertEquals(Set.of(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT), terrain.filter().geometry());
        assertTrue(node(graph, "terrain").accesses().containsAll(List.of(AvelGraphAccess.color("sceneTex"), AvelGraphAccess.depth(AvelHostGraphIds.MAIN_DEPTH))));
        AvelGraphNode shade = node(graph, "shade");
        assertEquals(AvelHostGraphIds.SHADOW, ((AvelGraphWork.SceneDraw) shade.work()).view());
        assertEquals(new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_FRAME), shade.condition());
        assertEquals(List.of(AvelGraphAccess.depth(AvelHostGraphIds.SHADOW_DEPTH)), shade.accesses());
        assertEquals(new AvelGraphWork.Compute(((AvelGraphWork.Compute) node(graph, "count").work()).shader(), new AvelGraphDispatch.Groups(4, 2, 1)), node(graph, "count").work());
        assertEquals(List.of(AvelGraphAccess.of("counts", AvelGraphUsage.STORAGE_WRITE)), node(graph, "count").accesses());
        assertTrue(node(graph, "tint").work() instanceof AvelGraphWork.Fullscreen);
        assertTrue(node(graph, "tint").accesses().contains(AvelGraphAccess.of("counts", AvelGraphUsage.STORAGE_READ)));
        assertEquals(List.of(AvelGraphAccess.sampled("sceneTex"), AvelGraphAccess.color(AvelHostGraphIds.OUTPUT)), node(graph, "final").accesses());
        assertEquals(List.of("terrain", "count", "tint", "final"), planned(graph).stream().filter(id -> !id.equals("shade")).toList());
    }

    @Test
    void imageStoredByTheShadowVertexStageIsAWriteClearedOnlyOnShadowRedraws() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\nimage voxels : R32UI size(16, 16, 16);\nimage light : RGBA16F size(16, 16, 16) keep;\n" + TERRAIN
                + "pass voxelize draws(terrain_solid) view(shadow) {\n    vertex {\n        imageStore(voxels, ivec3(vertex.position.xyz), uvec4(1u));\n        position = vertex.position;\n    }\n    fragment { }\n}\n"
                + "pass spread groups(2, 2, 2) {\n    compute(8, 8, 8) { imageStore(light, ivec3(compute.id), vec4(float(imageLoad(voxels, ivec3(compute.id)).r))); }\n}\n" + FINAL);
        assertTrue(node(graph, "voxelize").accesses().contains(AvelGraphAccess.of("voxels", AvelGraphUsage.STORAGE_WRITE)), () -> node(graph, "voxelize").accesses().toString());
        assertTrue(node(graph, "spread").accesses().contains(AvelGraphAccess.of("voxels", AvelGraphUsage.STORAGE_READ)));
        AvelGraphClear clear = ((AvelGraphResource.Texture) resource(graph, "voxels")).clear();
        assertEquals(new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_REDRAW), assertInstanceOf(AvelGraphClear.When.class, clear).condition());
        assertEquals(AvelGraphClear.KEEP, ((AvelGraphResource.Texture) resource(graph, "light")).clear());
        assertTrue(ids(graph).indexOf("voxelize") < ids(graph).indexOf("spread"));
    }

    @Test
    void sharedWorkGroupMemoryCompilesInComputeAndFailsElsewhere() throws IOException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are not on PATH");
        String source = "option int QUALITY = 2 values(1, 2);\ntarget sceneTex : RGBA16F;\nimage light : RGBA16F size(32, 32, 32) when(QUALITY == 2) size(16, 16, 16);\nbuffer hits size(4096) when(QUALITY == 2) size(512) {\n    uint hitCounts[];\n};\nshared vec4 tile[10][10];\n" + TERRAIN
                + "pass spread groups(2, 2, 2) {\n    compute(8, 8, 1) {\n        tile[compute.local.x][compute.local.y] = vec4(1.0);\n        barrier();\n        atomicAdd(hitCounts[compute.index], 1u);\n        imageStore(light, ivec3(compute.id), tile[0][0]);\n    }\n}\n" + FINAL;
        AvelNativeGraph graph = load(source);
        assertEquals(new AvelGraphSize.Fixed(32, 32, 32), ((AvelGraphResource.Texture) resource(graph, "light")).size());
        assertEquals(new AvelGraphSize.Fixed(4096, 1, 1), ((AvelGraphResource.Buffer) resource(graph, "hits")).size());
        assertEquals(new AvelGraphSize.Fixed(512, 1, 1), ((AvelGraphResource.Buffer) resource(new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(check("main.avsl", source), Map.of(new SymbolId("main.avsl", "QUALITY"), new Literal(AvelShaderType.INT, 1.0, null)), OVERWORLD), "hits")).size());
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            if (!target.supports(AvelShaderFeature.COMPUTE)) continue;
            AvelNativeGraph loaded = new AvelNativeGraphLoader(target).load(check("main.avsl", source), Map.of(), OVERWORLD);
            List<AvelEmittedShader> stages = AvelShaderEmitter.emit(loaded.programs().get(((AvelGraphWork.Compute) node(loaded, "spread").work()).shader()), target, AvelTestPrelude.HOST_UNIFORMS);
            assertTrue(stages.get(0).text().contains("shared vec4"), () -> stages.get(0).text());
            assertEquals(null, this.validate(new Job(target.toString(), target, stages)));
        }
        List<String> problems = failures("target sceneTex : RGBA16F;\nshared float sum[4];\nfloat total() { return sum[0]; }\n" + TERRAIN + "pass tint {\n    fragment { sceneTex = vec4(total()); }\n}\n" + FINAL);
        assertEquals(List.of("main.avsl:3: shared sum, which pass/tint/fragment cannot use"), problems);
    }

    @Test
    void importsRunWhereTheyAreImported() {
        String targets = "target sceneTex : RGBA16F;\n";
        AvelShaderSession.Result checked = check("targets.avsl", targets, "sky.avsl", "import \"targets.avsl\";\npass sky draws(sky) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.5); }\n}\n", "main.avsl", "import \"targets.avsl\";\nimport \"sky.avsl\";\n" + TERRAIN + FINAL);
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checked, Map.of(), OVERWORLD);
        assertEquals(List.of("sky", "terrain", "final"), ids(graph));
    }

    @Test
    void aPassSpanningSegmentsSplitsAndTheDefaultPassFillsEachSegmentWhereTheHostDrawsIt() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\n" + TERRAIN
                + "pass mobs draws(entities, translucent_entities) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.2); }\n}\n"
                + "pass rest draws(default) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.1); }\n}\n" + FINAL);
        assertEquals(List.of("terrain", "rest@opaque_terrain", "mobs@opaque_objects", "rest@opaque_objects", "rest@hand", "mobs@translucent", "rest@translucent", "rest@rest", "final"), ids(graph));
        assertEquals(Set.of(AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL), ((AvelGraphWork.SceneDraw) node(graph, "rest@opaque_terrain").work()).filter().geometry());
        assertEquals(Set.of(AvelGraphGeometry.TRANSLUCENT_ENTITIES), ((AvelGraphWork.SceneDraw) node(graph, "mobs@translucent").work()).filter().geometry());
        assertFalse(((AvelGraphWork.SceneDraw) node(graph, "rest@translucent").work()).filter().geometry().contains(AvelGraphGeometry.TRANSLUCENT_ENTITIES));
        assertTrue(graph.plan().stepOf("rest@hand") < graph.plan().stepOf("mobs@translucent"));
    }

    @Test
    void aDrawDeclaredAfterADrawOfALaterSegmentFailsNamingBoth() {
        List<String> problems = failures("target sceneTex : RGBA16F;\npass water draws(terrain_translucent) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.3); }\n}\n" + TERRAIN + FINAL);
        assertEquals(1, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("main.avsl:6: pass terrain draws TERRAIN_SOLID in host segment OPAQUE_TERRAIN"), problems::toString);
        assertTrue(problems.get(0).contains("pass water (main.avsl:2)"), problems::toString);
    }

    @Test
    void aDrawDependingOnANodeThatMustFollowADrawOfTheSameSegmentFailsNamingAllThree() {
        List<String> problems = failures("target sceneTex : RGBA16F;\ntarget maskTex : RGBA8;\npass solid draws(terrain_solid) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(1.0); }\n}\n"
                + "pass blur {\n    fragment { maskTex = texture(sceneTex, screen.uv); }\n}\n"
                + "pass cutout draws(terrain_cutout) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = texture(maskTex, vec2(0.5)); }\n}\n" + FINAL);
        assertEquals(1, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("main.avsl:10: pass cutout draws TERRAIN_CUTOUT in host segment OPAQUE_TERRAIN but depends on pass blur (main.avsl:7), which depends on pass solid (main.avsl:3)"), problems::toString);
    }

    @Test
    void aFullscreenPassBetweenSegmentsRunsThere() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\ntarget lightTex : RGBA16F;\n" + TERRAIN
                + "pass deferred {\n    fragment { lightTex = texture(sceneTex, screen.uv); }\n}\n"
                + "pass water draws(terrain_translucent) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = texture(lightTex, vec2(0.5)); }\n}\n" + FINAL);
        assertEquals(List.of("terrain", "deferred", "water", "final"), planned(graph));
    }

    @Test
    void theLaterSegmentOfASplitPassRunsWhereTheHostDrawsItNotWhereThePassIsDeclared() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\ntarget lightTex : RGBA16F;\n" + TERRAIN
                + "pass mobs draws(entities, translucent_entities) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.2); }\n}\n"
                + "pass deferred {\n    fragment { lightTex = texture(sceneTex, screen.uv); }\n}\n"
                + "pass water draws(terrain_translucent) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = texture(lightTex, vec2(0.5)); }\n}\n" + FINAL);
        assertEquals(List.of("terrain", "mobs@opaque_objects", "deferred", "water", "mobs@translucent", "final"), ids(graph));
    }

    @Test
    void fullscreenPassesAfterTheHandRepeatPerRegionWindow() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\ntarget skyTex : RGBA16F;\n"
                + "pass prepare {\n    fragment { skyTex = vec4(0.3); }\n}\n" + TERRAIN
                + "pass hand draws(hand_solid) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = texture(skyTex, vec2(0.5)); }\n}\n"
                + "pass deferred {\n    fragment { sceneTex = texture(skyTex, screen.uv); }\n}\n" + FINAL);
        assertEquals(List.of("prepare", "terrain", "hand", "deferred", "final"), ids(graph));
        Map<String, Boolean> windowed = new HashMap<>();
        for (String id : List.of("prepare", "deferred", "final")) windowed.put(id, ((AvelGraphWork.Fullscreen) node(graph, id).work()).isWindowed());
        assertEquals(Map.of("prepare", false, "deferred", true, "final", true), windowed);
    }

    @Test
    void readsAndWritesFollowTheVariantTheOptionsSelect() {
        String source = "option bool FOG = false;\ntarget sceneTex : RGBA16F;\ntarget fogTex : RGBA16F;\n" + TERRAIN
                + "pass fog when(FOG) {\n    fragment { fogTex = vec4(0.5); }\n}\n"
                + "pass final {\n    fragment {\n        vec4 color = texture(sceneTex, screen.uv);\n        if (FOG) color += texture(fogTex, screen.uv);\n        screen.color = color;\n    }\n}\n";
        AvelShaderSession.Result checked = check("main.avsl", source);
        AvelNativeGraphLoader loader = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450);
        AvelNativeGraph plain = loader.load(checked, Map.of(), OVERWORLD);
        assertEquals(List.of("terrain", "final"), ids(plain));
        assertFalse(node(plain, "final").accesses().contains(AvelGraphAccess.sampled("fogTex")));
        AvelNativeGraph foggy = loader.load(checked, Map.of(new SymbolId("main.avsl", "FOG"), new Literal(AvelShaderType.BOOL, 1.0, null)), OVERWORLD);
        assertEquals(List.of("terrain", "fog", "final"), ids(foggy));
        assertTrue(node(foggy, "final").accesses().contains(AvelGraphAccess.sampled("fogTex")));
    }

    @Test
    void liveOptionsBecomeGraphParametersAndConditions() {
        AvelNativeGraph graph = load("option live bool GLOW = true;\noption live bool FAST = false;\noption live int LEVEL = 1 values(0, 1, 2);\ntarget sceneTex : RGBA16F;\ntarget glowTex : RGBA16F;\n" + TERRAIN
                + "pass glow when(GLOW && !FAST) {\n    fragment { glowTex = texture(sceneTex, screen.uv) * float(LEVEL); }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) + texture(glowTex, screen.uv); }\n}\n");
        AvelGraphCondition glow = new AvelGraphCondition.All(List.of(new AvelGraphCondition.Parameter("GLOW"), new AvelGraphCondition.Not(new AvelGraphCondition.Parameter("FAST"))));
        assertEquals(glow, node(graph, "glow").condition());
        assertEquals(List.of(AvelGraphParameter.toggle("GLOW", true, true).withValue(1.0), AvelGraphParameter.toggle("FAST", false, true).withValue(0.0), AvelGraphParameter.of("LEVEL", AvelGraphParameter.Type.INT, 0.0, 2.0, 1.0, true).withValue(1.0)), graph.pipeline().parameters());
    }

    @Test
    void aLiveOptionInASceneWhenFoldsAndHandsTheGeometryToTheDefaultPass() {
        String source = "option live bool WAVES = true;\noption live bool GLOW = true;\ntarget sceneTex : RGBA16F;\ntarget glowTex : RGBA16F;\n" + TERRAIN
                + "pass waves draws(terrain_translucent) when(WAVES) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.1); }\n}\n"
                + "pass rest draws(default) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.2); }\n}\n"
                + "pass glow when(GLOW) {\n    fragment { glowTex = texture(sceneTex, screen.uv); }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) + texture(glowTex, screen.uv); }\n}\n";
        AvelShaderSession.Result checked = check("main.avsl", source);
        SymbolId waves = new SymbolId("main.avsl", "WAVES");
        AvelNativeGraphLoader loader = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450);
        AvelNativeGraph calm = loader.load(checked, Map.of(waves, new Literal(AvelShaderType.BOOL, 0, null)), OVERWORLD);
        assertFalse(ids(calm).contains("waves"));
        assertTrue(((AvelGraphWork.SceneDraw) node(calm, "rest@translucent").work()).filter().geometry().contains(AvelGraphGeometry.TERRAIN_TRANSLUCENT));
        assertEquals(Set.of(waves), calm.reloadOptions());
        AvelNativeGraph wavy = loader.load(checked, Map.of(), OVERWORLD);
        assertFalse(((AvelGraphWork.SceneDraw) node(wavy, "rest@translucent").work()).filter().geometry().contains(AvelGraphGeometry.TERRAIN_TRANSLUCENT));
        assertEquals(AvelGraphCondition.ALWAYS, node(wavy, "waves").condition());
    }

    @Test
    void twoPassesDrawingOneClassAfterFoldingAreAnError() {
        String source = "option live bool WAVES = true;\ntarget sceneTex : RGBA16F;\n" + TERRAIN
                + "pass waves draws(terrain_translucent) when(WAVES) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.1); }\n}\n"
                + "pass water draws(terrain_translucent, tripwire) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.2); }\n}\n" + FINAL;
        AvelShaderSession.Result checked = check("main.avsl", source);
        AvelNativeGraphLoader loader = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450);
        AvelNativeGraphException error = assertThrows(AvelNativeGraphException.class, () -> loader.load(checked, Map.of(), OVERWORLD));
        assertEquals(List.of("main.avsl:11: passes waves and water both draw terrain_translucent in view main; give one of them a when(...) that excludes the other"), describe(error.problems()));
        SymbolId waves = new SymbolId("main.avsl", "WAVES");
        assertEquals(List.of("terrain", "water", "final"), ids(loader.load(checked, Map.of(waves, new Literal(AvelShaderType.BOOL, 0, null)), OVERWORLD)));
    }

    @Test
    void worldAndShadowBlocksFoldIntoFrameSettings() {
        AvelNativeGraph graph = load("option int RES = 2048 values(1024, 2048);\noption live float TILT = 30.0 values(0.0, 30.0);\ntarget sceneTex : RGBA16F;\n"
                + "world {\n    clouds = off;\n    sunPathRotation = TILT;\n    separateAo = true;\n}\n"
                + "shadow {\n    resolution = RES;\n    distance = 96.0;\n    distortion = 0.85;\n    hardwareFiltering = true;\n    entities = false;\n}\n" + TERRAIN + FINAL);
        AvelNativeShadowSettings shadow = new AvelNativeShadowSettings(2048, 96.0f, -1.0f, 1.0f, OptionalDouble.of(0.85), true, true, true, false, true, true, true);
        assertEquals(shadow, graph.shadow());
        AvelNativeWorldSettings world = new AvelNativeWorldSettings(true, true, true, true, AvelNativeWorldSettings.Clouds.OFF, true, true, true, true, true, true, false, false, 30.0f);
        assertEquals(world, graph.world());
        assertEquals(Set.of(new SymbolId("main.avsl", "TILT")), graph.reloadOptions());
        assertEquals(AvelNativeShadowSettings.DEFAULTS, load("target sceneTex : RGBA16F;\n" + TERRAIN + FINAL).shadow());
    }

    @Test
    void everyBadSettingIsReportedAtItsLine() {
        List<String> problems = failures("option int RES = 2048 values(1024, 2048);\ntarget sceneTex : RGBA16F;\n"
                + "world {\n    clouds = thick;\n    sun = RES;\n}\n"
                + "shadow {\n    resolution = 1.5;\n    blur = 2.0;\n    distance = 96.0;\n    distance = 64.0;\n}\n" + TERRAIN + FINAL);
        assertEquals(List.of("main.avsl:11: shadow.distance is set twice; first at main.avsl:10", "main.avsl:8: shadow.resolution takes a whole number or an option of type int; \"1.5\" is neither", "main.avsl:5: world.sun takes true, false or an option of type bool; RES is int", "main.avsl:4: world.clouds takes off, fast or fancy, not \"thick\"", "main.avsl:9: unknown setting shadow.blur"), problems);
    }

    @Test
    void aWhenOnALiveOptionThatNoGraphConditionExpressesFails() {
        List<String> problems = failures("option live int LEVEL = 1 values(0, 1, 2);\ntarget sceneTex : RGBA16F;\n" + TERRAIN + "pass extra when(LEVEL > 1) {\n    fragment { sceneTex = vec4(0.0); }\n}\n" + FINAL);
        assertEquals(List.of("main.avsl:7: when(...) of pass extra still depends on a live option here; a pass switches at runtime only through &&, || and ! over live bool options"), problems);
    }

    @Test
    void targetsMapToGraphTexturesWithTheirSizeClearMipmapsAndHistory() {
        AvelNativeGraph graph = load("option int QUALITY = 1 values(0, 1);\ntarget sceneTex : RGBA16F mipmaps;\ntarget skyTex : RGBA16F clear(0.0, 0.0, 0.0, 1.0);\ntarget historyTex : RGBA16F keep;\n"
                + "target glowTex : RGBA16F scale(0.5, 0.5) when(QUALITY == 1) scale(0.25, 0.25);\ntarget skyMap : RGBA16F size(192, 108);\ntarget shadowTint : RGBA8 shadow clear(1.0, 1.0, 1.0, 1.0);\n" + TERRAIN
                + "pass tint draws(entities) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { shadowTint = vec4(0.5); }\n}\n"
                + "pass sky {\n    fragment { skyTex = texture(shadowTint, screen.uv); }\n}\npass map {\n    fragment { skyMap = vec4(1.0); }\n}\n"
                + "pass bloom mipmaps(sceneTex) {\n    fragment { glowTex = textureLod(sceneTex, screen.uv, 2.0) + texture(skyTex, screen.uv) + texture(skyMap, screen.uv); }\n}\n"
                + "pass blend {\n    fragment { historyTex = mix(texture(previous(historyTex), screen.uv), texture(glowTex, screen.uv), 0.1); }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(historyTex, screen.uv); }\n}\n");
        AvelGraphResource.Texture scene = (AvelGraphResource.Texture) resource(graph, "sceneTex");
        assertEquals("RGBA16F", scene.format());
        assertEquals(AvelGraphSize.RENDER, scene.size());
        assertEquals(0, scene.mipLevels());
        assertEquals(new AvelGraphClear.Color(0.0f, 0.0f, 0.0f, 1.0f), resource(graph, "skyTex").clear());
        assertEquals(AvelGraphClear.KEEP, resource(graph, "historyTex").clear());
        assertEquals(1, ((AvelGraphResource.Texture) resource(graph, "historyTex")).history());
        assertEquals(0, ((AvelGraphResource.Texture) resource(graph, "skyTex")).history());
        assertEquals(new AvelGraphSize.Scaled(0.5f, 0.5f), ((AvelGraphResource.Texture) resource(graph, "glowTex")).size());
        assertEquals(new AvelGraphSize.Fixed(192, 108, 1), ((AvelGraphResource.Texture) resource(graph, "skyMap")).size());
        AvelGraphResource.Texture tint = (AvelGraphResource.Texture) resource(graph, "shadowTint");
        assertEquals(new AvelGraphSize.ShadowMap(AvelHostGraphIds.SHADOW), tint.size());
        assertEquals(new AvelGraphClear.When(new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_REDRAW), new AvelGraphClear.Color(1.0f, 1.0f, 1.0f, 1.0f)), tint.clear());
        assertEquals(List.of("terrain", "tint", "sky", "map", "bloom/mipmaps/sceneTex", "bloom", "blend", "final"), ids(graph));
        assertEquals(List.of(AvelGraphAccess.of("sceneTex", AvelGraphUsage.MIPMAP)), node(graph, "bloom/mipmaps/sceneTex").accesses());
        assertTrue(node(graph, "blend").accesses().contains(AvelGraphAccess.previous("historyTex", 1)));
    }

    @Test
    void aSizeOnALiveOptionFails() {
        List<String> problems = failures("option live int QUALITY = 1 values(0, 1);\ntarget sceneTex : RGBA16F scale(0.5, 0.5) when(QUALITY == 1) scale(1.0, 1.0);\n" + TERRAIN + FINAL);
        assertEquals(List.of("main.avsl:2: the size of sceneTex depends on a live option; sizes change only when the pack reloads"), problems);
    }

    @Test
    void blendAndDepthStateReachTheRaster() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\ntarget maskTex : RGBA8;\n" + TERRAIN
                + "pass water draws(terrain_translucent) depth(less_equal, readonly) blend(alpha, maskTex: off) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.5); maskTex = vec4(1.0); }\n}\n"
                + "pass clouds draws(clouds) depth(off) blend(add) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.1); }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) * texture(maskTex, screen.uv); }\n}\n");
        AvelGraphWork.SceneDraw water = (AvelGraphWork.SceneDraw) node(graph, "water").work();
        assertEquals(AvelGraphBlend.ALPHA, water.raster().blend());
        assertEquals(Map.of("maskTex", AvelGraphBlend.OFF), water.raster().blendByResource());
        assertEquals(AvelGraphDepthTest.TEST_ONLY, water.raster().depthTest());
        assertTrue(node(graph, "water").accesses().contains(AvelGraphAccess.of(AvelHostGraphIds.MAIN_DEPTH, AvelGraphUsage.DEPTH_READ)));
        AvelGraphWork.SceneDraw clouds = (AvelGraphWork.SceneDraw) node(graph, "clouds").work();
        assertEquals(AvelGraphDepthTest.OFF, clouds.raster().depthTest());
        assertEquals(List.of(AvelGraphAccess.color("sceneTex")), node(graph, "clouds").accesses());
    }

    @Test
    void computeDispatchesCoverTheirResourceOrReadTheCountsFromABuffer() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\nimage counts : R32UI size(60, 64);\nimage half : RGBA16F scale(0.5, 0.5);\nbuffer args size(16) {\n    uint x;\n    uint y;\n    uint z;\n    uint w;\n};\n" + TERRAIN
                + "pass fill groups(counts) {\n    compute(8, 8) { imageStore(counts, ivec2(compute.id.xy), uvec4(1u)); x = 1u; }\n}\n"
                + "pass blur scale(0.5, 0.5) {\n    compute(8, 8) { imageStore(half, ivec2(compute.id.xy), vec4(float(imageLoad(counts, ivec2(0)).r))); }\n}\n"
                + "pass spread groups(args, 0) {\n    compute(8, 8) { imageStore(half, ivec2(compute.id.xy), vec4(0.0)); }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) + texture(half, screen.uv); }\n}\n");
        assertEquals(new AvelGraphDispatch.Groups(8, 8, 1), ((AvelGraphWork.Compute) node(graph, "fill").work()).dispatch());
        assertEquals(new AvelGraphDispatch.Scaled(0.5f, 0.5f), ((AvelGraphWork.Compute) node(graph, "blur").work()).dispatch());
        assertEquals(new AvelGraphDispatch.Indirect("args", 0), ((AvelGraphWork.Compute) node(graph, "spread").work()).dispatch());
        assertTrue(node(graph, "spread").accesses().contains(AvelGraphAccess.of("args", AvelGraphUsage.INDIRECT)));
        assertEquals(List.of("terrain", "fill", "blur", "spread", "final"), planned(graph));
    }

    @Test
    void hostDepthSnapshotsAreCopiedWhereTheHostTakesThem() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\n" + TERRAIN
                + "pass water draws(terrain_translucent) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.5); }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) * texture(depthtex1, screen.uv).r; }\n}\n");
        assertEquals(List.of("terrain", "copy:depthtex1", "water", "final"), ids(graph));
        assertTrue(node(graph, "final").accesses().contains(AvelGraphAccess.sampled(AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS)));
        assertEquals(AvelGraphSize.RENDER, ((AvelGraphResource.Texture) resource(graph, AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS)).size());
    }

    @Test
    void anOutputTargetIsCopiedToTheScreenAtTheEnd() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F output;\n" + TERRAIN);
        assertEquals(List.of("terrain", "copy:output"), ids(graph));
        assertEquals(List.of(AvelGraphAccess.of("sceneTex", AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(AvelHostGraphIds.OUTPUT, AvelGraphUsage.COPY_TARGET)), node(graph, "copy:output").accesses());
        assertEquals(List.of("terrain", "copy:output"), planned(graph));
    }

    @Test
    void twoFrameResultsLeftByTheOptionsFailNamingBoth() {
        String source = "option bool A = true;\noption bool B = true;\ntarget sceneTex : RGBA16F;\n" + TERRAIN
                + "pass first when(A) {\n    fragment { screen.color = vec4(1.0); }\n}\npass second when(B) {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";
        assertEquals(List.of("main.avsl:11: pass second writes the frame result in minecraft:overworld, as does pass first (main.avsl:8); a frame has exactly one"), failures(source));
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(check("main.avsl", source), Map.of(new SymbolId("main.avsl", "A"), new Literal(AvelShaderType.BOOL, 0.0, null)), OVERWORLD);
        assertEquals(List.of("terrain", "second"), ids(graph));
    }

    @Test
    void aPassTheTargetCannotRunIsTurnedOffWhenTheFrameStaysWhole() {
        AvelShaderSession.Result checked = check("main.avsl", "target sceneTex : RGBA16F;\nimage counts : R32UI size(64, 64);\n" + TERRAIN
                + "pass count groups(4, 4) {\n    compute(8, 8) { imageStore(counts, ivec2(compute.id.xy), uvec4(1u)); }\n}\n" + FINAL);
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_330).load(checked, Map.of(), OVERWORLD);
        assertFalse(node(graph, "count").isEnabled());
        assertEquals(List.of("main.avsl:7: pass count: pass/count/compute needs compute shaders, image load and store, which GLSL_330 lacks"), describe(graph.warnings()));
        assertEquals(List.of("terrain", "final"), planned(graph));
        assertEquals(2, graph.programs().size());
    }

    @Test
    void aComputePassThatRunsOnceRunsOnTheFirstFrameOfThePipelineAndWritesOnlyKeptResources() {
        String passes = "pass table once groups(4, 4) {\n    compute(8, 8) { imageStore(counts, ivec2(compute.id.xy), uvec4(1u)); }\n}\n";
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(check("main.avsl", "target sceneTex : RGBA16F;\nimage counts : R32UI size(64, 64) keep;\n" + TERRAIN + passes + FINAL), Map.of(), OVERWORLD);
        assertEquals(new AvelGraphCondition.Flag(AvelHostGraphIds.SETUP_FRAME), node(graph, "table").condition());
        AvelShaderSession.Result cleared = check("main.avsl", "target sceneTex : RGBA16F;\nimage counts : R32UI size(64, 64);\n" + TERRAIN + passes + FINAL);
        AvelNativeGraphException error = assertThrows(AvelNativeGraphException.class, () -> new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(cleared, Map.of(), OVERWORLD));
        assertEquals(List.of("main.avsl:7: pass table runs once but writes counts, which is cleared every frame; declare it keep"), describe(error.problems()));
    }

    @Test
    void aSceneDrawStoringFromItsVertexStageIsTurnedOffOnADeviceWithoutVertexStores() {
        AvelShaderSession.Result checked = check("main.avsl", "target sceneTex : RGBA16F;\nimage counts : R32UI size(64, 64);\n" + TERRAIN
                + "pass mark draws(entities) {\n    vertex {\n        imageStore(counts, ivec2(0), uvec4(1u));\n        position = vertex.position;\n    }\n    fragment { sceneTex = vec4(1.0); }\n}\n" + FINAL);
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.VULKAN_450, Set.of(AvelShaderFeature.VERTEX_STORES)).load(checked, Map.of(), OVERWORLD);
        assertFalse(node(graph, "mark").isEnabled());
        assertEquals(List.of("main.avsl:7: pass mark: pass/mark/vertex needs " + AvelShaderFeature.VERTEX_STORES.description + ", which this GPU lacks"), describe(graph.warnings()));
        assertTrue(node(new AvelNativeGraphLoader(AvelShaderTarget.VULKAN_450).load(checked, Map.of(), OVERWORLD), "mark").isEnabled());
    }

    @Test
    void aPassTheFrameNeedsThatTheTargetCannotRunFailsTheLoad() {
        AvelShaderSession.Result checked = check("main.avsl", "target sceneTex : RGBA16F;\nimage counts : R32UI size(64, 64);\n" + TERRAIN
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) * float(imageLoad(counts, ivec2(0)).r); }\n}\n");
        assertEquals(List.of("main.avsl:7: pass final: pass/final/fragment needs image load and store, which GLSL_330 lacks"), failures(AvelShaderTarget.GLSL_330, checked));
    }

    @Test
    void oneRunReportsEveryProblemWithItsLine() {
        List<String> problems = failures("option live int LEVEL = 1 values(0, 1, 2);\ntarget sceneTex : RGBA16F;\ntarget glowTex : RGBA16F scale(0.5, 0.5) when(LEVEL == 2) scale(1.0, 1.0);\n"
                + "pass water draws(terrain_translucent) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.5); }\n}\n" + TERRAIN
                + "pass glow when(LEVEL != 0) {\n    fragment { glowTex = vec4(1.0); }\n}\n" + FINAL);
        assertEquals(3, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("main.avsl:3: the size of glowTex"), problems::toString);
        assertTrue(problems.get(1).startsWith("main.avsl:12: when(...) of pass glow"), problems::toString);
        assertTrue(problems.get(2).startsWith("main.avsl:8: pass terrain draws TERRAIN_SOLID"), problems::toString);
    }

    @Test
    void anOptionOnlyOnePassReadsRelinksAndChangesOnlyThatNode() {
        SymbolId strength = new SymbolId("main.avsl", "GLOW_STRENGTH");
        AvelShaderSession.Result checked = check("main.avsl", "option float GLOW_STRENGTH = 1.0 values(0.5, 1.0);\ntarget sceneTex : RGBA16F;\ntarget glowTex : RGBA16F;\n" + TERRAIN
                + "pass glow {\n    fragment { glowTex = texture(sceneTex, screen.uv) * GLOW_STRENGTH; }\n}\n"
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) + texture(glowTex, screen.uv); }\n}\n");
        AvelNativeGraphLoader loader = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450);
        AvelNativeGraph before = loader.load(checked, Map.of(), OVERWORLD);
        AvelNativeGraph after = loader.load(checked, Map.of(strength, new Literal(AvelShaderType.FLOAT, 0.5, null)), OVERWORLD);
        assertSame(before.programs().get(shader(before, "terrain")), after.programs().get(shader(after, "terrain")));
        assertSame(before.programs().get(shader(before, "final")), after.programs().get(shader(after, "final")));
        assertNotSame(before.programs().get(shader(before, "glow")), after.programs().get(shader(after, "glow")));
        assertEquals(Set.of("glow"), AvelPlanDiff.between(before.plan(), after.plan()).nodes());
    }

    @Test
    void aDimensionChangeRelinksOnlyThePassesThatTestIt() {
        AvelShaderSession.Result checked = check("main.avsl", "dimension NETHER = \"minecraft:the_nether\";\ntarget sceneTex : RGBA16F;\n" + TERRAIN
                + "pass final {\n    fragment {\n        if (NETHER) screen.color = vec4(1.0, 0.0, 0.0, 1.0);\n        else screen.color = texture(sceneTex, screen.uv);\n    }\n}\n");
        AvelNativeGraphLoader loader = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450);
        AvelNativeGraph overworld = loader.load(checked, Map.of(), OVERWORLD);
        AvelNativeGraph nether = loader.load(checked, Map.of(), "minecraft:the_nether");
        assertSame(overworld.programs().get(shader(overworld, "terrain")), nether.programs().get(shader(nether, "terrain")));
        assertNotSame(overworld.programs().get(shader(overworld, "final")), nether.programs().get(shader(nether, "final")));
        assertTrue(node(overworld, "final").accesses().contains(AvelGraphAccess.sampled("sceneTex")));
        assertEquals(List.of(AvelGraphAccess.color(AvelHostGraphIds.OUTPUT)), node(nether, "final").accesses());
    }

    @Test
    void theShadowDepthWithoutTranslucentsIsTakenBetweenTheOpaqueAndTranslucentShadowDraws() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\n"
                + "pass solid draws(terrain_solid) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n"
                + "pass glass draws(terrain_translucent) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n" + TERRAIN
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) * texture(shadowtex1, screen.uv).r * texture(shadowtex0, screen.uv).r; }\n}\n");
        assertEquals(List.of("solid", "copy:shadowtex1", "glass", "terrain", "final"), ids(graph));
        AvelGraphCondition onShadowFrames = new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_FRAME);
        assertEquals(onShadowFrames, node(graph, "copy:shadowtex1").condition());
        assertEquals(AvelGraphClear.KEEP, resource(graph, AvelHostGraphIds.SHADOW_DEPTH_WITHOUT_TRANSLUCENTS).clear());
        assertEquals(new AvelGraphClear.When(new AvelGraphCondition.Flag(AvelHostGraphIds.SHADOW_REDRAW), new AvelGraphClear.Depth(1.0f)), resource(graph, AvelHostGraphIds.SHADOW_DEPTH).clear());
        assertEquals(List.of("solid", "copy:shadowtex1", "glass", "terrain", "final"), planned(graph));
    }

    @Test
    void aShadowPassDrawingBothHalvesSplitsAroundTheShadowDepthCopy() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\n"
                + "pass casters draws(terrain_solid, entities, terrain_translucent) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n"
                + "pass cutout draws(terrain_cutout) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n" + TERRAIN
                + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv) * texture(shadowtex1, screen.uv).r; }\n}\n");
        assertEquals(List.of("casters@opaque", "cutout", "copy:shadowtex1", "casters@translucent", "terrain", "final"), ids(graph));
        AvelGraphWork.SceneDraw translucent = (AvelGraphWork.SceneDraw) node(graph, "casters@translucent").work();
        assertEquals(Set.of(AvelGraphGeometry.TERRAIN_TRANSLUCENT), translucent.filter().geometry());
    }

    @Test
    void anOpaqueShadowDrawDeclaredAfterATranslucentOneIsAnError() {
        List<String> failures = failures("target sceneTex : RGBA16F;\n"
                + "pass glass draws(terrain_translucent) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n"
                + "pass solid draws(terrain_solid) view(shadow) {\n    vertex { position = vertex.position; }\n    fragment { }\n}\n" + TERRAIN + FINAL);
        assertEquals(List.of("main.avsl:6: pass solid draws opaque shadow casters after the translucent ones of pass glass (main.avsl:2), but the shadow depth without translucents is taken between them; declare pass solid first"), failures);
    }

    private static AvelShaderSession.Result checkExample(String pack) {
        AvelShaderSession session = new AvelShaderSession(path -> resource(pack, path), List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel")));
        AvelShaderSession.Result checked = session.check("pack.avsl");
        assertEquals(List.of(), describe(checked.problems()), pack);
        assertEquals(List.of(), describe(checked.warnings()), pack);
        return checked;
    }

    /** The option values of the defaults and of every profile of the pack's menu, by profile name. */
    private static Map<String, Map<SymbolId, Literal>> profiles(AvelShaderSession.Result checked) {
        Map<String, Map<SymbolId, Literal>> profiles = new LinkedHashMap<>();
        profiles.put("defaults", Map.of());
        for (Profile profile : checked.menu().profiles()) profiles.put(profile.name(), checked.menu().values(profile));
        return profiles;
    }

    /** Host segment of a camera draw, null for every other node. */
    private static AvelGraphAnchor segment(AvelGraphNode node) {
        if (!(node.work() instanceof AvelGraphWork.SceneDraw draw) || draw.view().equals(AvelHostGraphIds.SHADOW)) return null;
        return draw.filter().first().anchor();
    }

    /**
     * Checks a plan against the order of {@code AvelFrameScheduler}: shadow draws before the first camera draw, camera draws
     * in segment order, deferred work only between the hand and the translucent segments, the screen written last.
     */
    private static List<String> schedulerOrderFailures(AvelNativeGraph graph) {
        List<AvelGraphNode> runs = new ArrayList<>();
        for (AvelPlanStep step : graph.plan().steps()) {
            if (step instanceof AvelPlanStep.Run run && !run.node().id().startsWith("copy:")) runs.add(run.node());
        }
        List<String> failures = new ArrayList<>();
        int firstCameraDraw = -1;
        AvelGraphAnchor lastSegment = null;
        for (int i = 0; i < runs.size(); i++) {
            AvelGraphNode node = runs.get(i);
            AvelGraphAnchor segment = segment(node);
            boolean isShadowDraw = node.work() instanceof AvelGraphWork.SceneDraw && segment == null;
            if (isShadowDraw && firstCameraDraw >= 0) failures.add("shadow draw " + node.id() + " runs after camera draw " + runs.get(firstCameraDraw).id());
            if (segment != null) {
                if (lastSegment != null && segment.compareTo(lastSegment) < 0) failures.add(node.id() + " draws " + segment + " after " + lastSegment);
                if (firstCameraDraw < 0) firstCameraDraw = i;
                lastSegment = segment;
                continue;
            }
            if (isShadowDraw || lastSegment == null) continue;
            AvelGraphAnchor next = null;
            for (int j = i + 1; j < runs.size() && next == null; j++) next = segment(runs.get(j));
            boolean isDeferred = lastSegment.compareTo(AvelGraphAnchor.HAND) <= 0 && next != null && next.compareTo(AvelGraphAnchor.TRANSLUCENT) >= 0;
            if (next != null && !isDeferred) failures.add(node.id() + " runs between " + lastSegment + " and " + next + ", where the scheduler runs no pass");
        }
        if (!runs.get(runs.size() - 1).accesses().contains(AvelGraphAccess.color(AvelHostGraphIds.OUTPUT))) failures.add("the last pass does not write the screen: " + runs);
        return failures;
    }

    /**
     * Loads both example packs on every target, in every dimension, with the defaults and with every profile: the plan keeps
     * the scheduler order, and every program of the graph and every menu layer emits and passes the reference compilers.
     * Only GL 3.30 and 4.10 may turn passes off, for the compute and storage features they lack.
     */
    @Test
    void theExamplePacksLoadAndCompileOnEveryTargetDimensionAndProfile() throws IOException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are not on PATH");
        Map<String, Job> jobs = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        for (String pack : EXAMPLE_PACKS) {
            AvelShaderSession.Result checked = checkExample(pack);
            List<AvelShaderModule> modules = List.copyOf(checked.modules().values());
            for (AvelShaderTarget target : AvelShaderTarget.values()) {
                AvelNativeGraphLoader loader = new AvelNativeGraphLoader(target);
                for (String dimension : DIMENSIONS) {
                    for (Map.Entry<String, Map<SymbolId, Literal>> profile : profiles(checked).entrySet()) {
                        String where = pack + " " + target + " " + dimension + " " + profile.getKey();
                        AvelNativeGraph graph;
                        try {
                            graph = loader.load(checked, profile.getValue(), dimension);
                        } catch (AvelNativeGraphException exception) {
                            failures.add(where + ": " + describe(exception.problems()));
                            continue;
                        }
                        for (String failure : schedulerOrderFailures(graph)) failures.add(where + ": " + failure);
                        if (target.supports(AvelShaderFeature.COMPUTE) && !graph.warnings().isEmpty()) failures.add(where + ": " + describe(graph.warnings()));
                        for (Map.Entry<AvelGraphShader, List<AvelLinkedShader>> program : graph.programs().entrySet()) {
                            List<AvelEmittedShader> stages = AvelShaderEmitter.emit(program.getValue(), target, AvelTestPrelude.HOST_UNIFORMS);
                            jobs.putIfAbsent(target + " " + texts(stages), new Job(where + " " + program.getKey(), target, stages));
                        }
                    }
                }
                for (AvelShaderSession.PlacedLayer placed : checked.layers()) {
                    if (placed.layer().entries().isEmpty()) continue;
                    List<AvelEmittedShader> stages = AvelShaderEmitter.emit(AvelShaderLinker.link(modules, placed.layer().entries(), AvelShaderSpecialization.DEFAULTS), target, AvelTestPrelude.HOST_UNIFORMS);
                    jobs.putIfAbsent(target + " " + texts(stages), new Job(pack + " " + target + " layer " + placed.layer().name(), target, stages));
                }
            }
        }
        jobs.values().parallelStream().map(this::validate).filter(failure -> failure != null).sequential().forEach(failures::add);
        assertEquals(List.of(), failures, () -> failures.size() + " failures:\n" + String.join("\n\n", failures));
    }

    @Test
    void theExamplePackFoldsItsWorldAndShadowBlocks() {
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checkExample("pack"), Map.of(), OVERWORLD);
        assertEquals(new AvelNativeShadowSettings(2048, 128.0f, -1.0f, 0.25f, OptionalDouble.of(0.85f), true, true, true, true, true, true, true), graph.shadow());
        assertEquals(new AvelNativeWorldSettings(true, true, true, true, AvelNativeWorldSettings.Clouds.OFF, true, true, true, true, true, true, false, true, -25.0f), graph.world());
    }

    @Test
    void theExamplePackBlendsTranslucentItemsOverTheLitSceneWithoutTheirGbuffer() {
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checkExample("pack"), Map.of(), OVERWORLD);
        for (String id : List.of("translucents@translucent", "translucents@rest")) {
            AvelGraphNode node = node(graph, id);
            assertEquals(AvelGraphBlend.ALPHA, ((AvelGraphWork.SceneDraw) node.work()).raster().blend(), id);
            List<String> colors = node.accesses().stream().filter(access -> access.usage() == AvelGraphUsage.COLOR_ATTACHMENT).map(AvelGraphAccess::resource).toList();
            assertEquals(List.of("sceneTex"), colors, id);
            assertTrue(graph.plan().stepOf(id) > graph.plan().stepOf("lighting"), id);
        }
        assertEquals(Set.of(AvelGraphGeometry.HAND_TRANSLUCENT), ((AvelGraphWork.SceneDraw) node(graph, "translucents@rest").work()).filter().geometry());
    }

    @Test
    void theExamplePackKeepsModGlowOfTerrainForTheDeferredLighting() {
        AvelNativeGraph graph = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checkExample("pack"), Map.of(), OVERWORLD);
        assertEquals(new AvelGraphClear.Color(0.0f, 0.0f, 0.0f, 0.0f), resource(graph, "glowTex").clear());
        assertTrue(node(graph, "terrain").accesses().contains(AvelGraphAccess.color("glowTex")));
        assertTrue(node(graph, "lighting").accesses().stream().anyMatch(access -> access.resource().equals("glowTex") && access.usage() == AvelGraphUsage.SAMPLED));
        assertTrue(graph.plan().stepOf("terrain") < graph.plan().stepOf("lighting"));
        assertTrue(node(graph, "blockEntities").accesses().stream().noneMatch(access -> access.resource().equals("glowTex")));
    }

    @Test
    void anExamplePackOptionOnlyTheFinalPassReadsChangesOnlyThatNode() {
        AvelShaderSession.Result checked = checkExample("pack");
        Option aberration = null;
        for (AvelShaderModule module : checked.modules().values()) {
            for (Option option : module.options()) {
                if (option.id().name().equals("CHROMATIC_ABERRATION")) aberration = option;
            }
        }
        AvelNativeGraphLoader loader = new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450);
        AvelNativeGraph before = loader.load(checked, Map.of(), OVERWORLD);
        AvelNativeGraph after = loader.load(checked, Map.of(aberration.id(), aberration.values().get(4)), OVERWORLD);
        assertEquals(Set.of("final"), AvelPlanDiff.between(before.plan(), after.plan()).nodes());
    }

    private static String texts(List<AvelEmittedShader> stages) {
        StringBuilder text = new StringBuilder();
        for (AvelEmittedShader stage : stages) text.append(stage.text()).append('\0');
        return text.toString();
    }

    private record Job(String name, AvelShaderTarget target, List<AvelEmittedShader> stages) {
    }

    private String validate(Job job) {
        try {
            Path folder = Files.createTempDirectory(this.directory, "program");
            List<Path> files = new ArrayList<>();
            for (AvelEmittedShader stage : job.stages()) {
                Path file = AvelShaderCompilers.write(folder, "stage", stage);
                files.add(file);
                String error = AvelShaderCompilers.compile(file, job.target());
                if (error != null) return job.name() + " " + stage.reflection().entry() + ":\n" + error + AvelShaderCompilers.numbered(stage.text());
            }
            if (files.size() < 2) return null;
            String error = AvelShaderCompilers.link(files, job.target());
            return error == null ? null : job.name() + " link:\n" + error;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static AvelGraphShader shader(AvelNativeGraph graph, String node) {
        AvelGraphWork work = node(graph, node).work();
        if (work instanceof AvelGraphWork.SceneDraw draw) return draw.defaultShader();
        return ((AvelGraphWork.Fullscreen) work).shader();
    }

    @Test
    void theLoaderHandsOutTheMappingTheProgramsAreNumberedBy() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\nblocks WATER(\"minecraft:water\", \"minecraft:flowing_water\");\nblocks LOGS(\"#minecraft:logs[axis=y|x]\", \"somemod:log\");\nitems TORCH(\"minecraft:torch\");\nentities UNDEAD(\"#minecraft:undead\");\n"
                + "pass sky draws(sky) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(float(LOGS), float(WATER), 0.0, 1.0); }\n}\n"
                + "pass terrain draws(terrain_solid) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(float(WATER), float(LOGS), float(TORCH), float(UNDEAD)); }\n}\n" + FINAL);
        assertEquals(List.of("minecraft:water", "minecraft:flowing_water"), graph.materials().blocks().get(1));
        assertEquals(List.of("%minecraft:logs:axis=y,x", "somemod:log"), graph.materials().blocks().get(2));
        assertEquals(Map.of(1, List.of("minecraft:torch")), graph.materials().items());
        assertEquals(Map.of(1, List.of("%minecraft:undead")), graph.materials().entities());
        for (String pass : List.of("sky", "terrain")) {
            StringBuilder text = new StringBuilder();
            for (AvelLinkedShader stage : graph.programs().get(((AvelGraphWork.SceneDraw) node(graph, pass).work()).defaultShader())) {
                for (AvelEmittedShader emitted : AvelShaderEmitter.emit(List.of(stage), AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS)) text.append(emitted.text());
            }
            assertTrue(text.toString().contains(pass.equals("sky") ? "vec4(2.0, 1.0, 0.0, 1.0)" : "vec4(1.0, 2.0, 1.0, 1.0)"), text::toString);
        }
    }

    @Test
    void aMaterialGroupInAPassConditionDecidesWhetherThePassExists() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\nblocks WATER(\"minecraft:water\");\nblocks LEAVES(\"#minecraft:leaves\");\n" + TERRAIN
                + "pass yes when(LEAVES == 2) {\n    fragment { sceneTex = vec4(1.0); }\n}\npass no when(LEAVES == 1) {\n    fragment { sceneTex = vec4(0.0); }\n}\n" + FINAL);
        assertEquals(List.of("terrain", "yes", "final"), ids(graph));
    }

    @Test
    void aBasicPassTakesLeashesAndDebugShapesAndLeavesTheRestToTheDefaultPass() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\n" + TERRAIN
                + "pass leash draws(basic) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.4); }\n}\n"
                + "pass outline draws(lines) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.3); }\n}\n"
                + "pass rest draws(default) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.1); }\n}\n" + FINAL);
        assertEquals(Set.of(AvelGraphGeometry.BASIC), ((AvelGraphWork.SceneDraw) node(graph, "leash").work()).filter().geometry());
        assertEquals(Set.of(AvelGraphGeometry.LINES), ((AvelGraphWork.SceneDraw) node(graph, "outline").work()).filter().geometry());
        Set<AvelGraphGeometry> rest = ((AvelGraphWork.SceneDraw) node(graph, "rest@opaque_objects").work()).filter().geometry();
        assertFalse(rest.contains(AvelGraphGeometry.BASIC) || rest.contains(AvelGraphGeometry.LINES), rest::toString);
    }

    @Test
    void basicBatchesFallBackToTheDefaultPassWhenNoPassDeclaresThem() {
        AvelNativeGraph graph = load("target sceneTex : RGBA16F;\n" + TERRAIN
                + "pass outline draws(lines) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.3); }\n}\n"
                + "pass rest draws(default) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(0.1); }\n}\n" + FINAL);
        Set<AvelGraphGeometry> rest = ((AvelGraphWork.SceneDraw) node(graph, "rest@opaque_objects").work()).filter().geometry();
        assertTrue(rest.contains(AvelGraphGeometry.BASIC), rest::toString);
        assertFalse(rest.contains(AvelGraphGeometry.LINES), rest::toString);
    }
}

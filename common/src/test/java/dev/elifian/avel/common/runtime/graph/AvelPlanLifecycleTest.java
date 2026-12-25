package dev.elifian.avel.common.runtime.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.elifian.avel.common.api.shader.AvelInjectionProvider;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.graph.AvelNativeGraph;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphLoader;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.program.AvelElementVariantSelector;
import dev.elifian.avel.common.runtime.program.AvelFakeGpu;
import dev.elifian.avel.common.runtime.program.AvelPrograms;
import dev.elifian.avel.common.runtime.program.AvelTransformCompiler;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class AvelPlanLifecycleTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String TWO_PASSES = "target sceneTex : RGBA16F;\n"
            + "pass fill {\n    fragment { sceneTex = vec4(1.0); }\n}\n"
            + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";

    private static final String DRAWN = "target sceneTex : RGBA16F;\n"
            + "pass terrain draws(terrain_solid) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(%s); }\n}\n"
            + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";
    private static final AvelDrawKey SOLID = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV2", "Normal")), AvelAlphaTest.OFF, List.of(), true, true);

    private final AvelFakeGpu gpu = new AvelFakeGpu();
    private final List<String> compileErrors = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private boolean isWaving;
    private final AvelFamilyInjections familyInjections = new AvelFamilyInjections(List.of(new WavingTerrain(AvelShaderInjection.builder("test").hookSource(AvelShaderHook.VERTEX_BEFORE, "avel_position.y += 1.0;").activeWhile(() -> this.isWaving).build())));
    private final AvelPrograms programs = new AvelPrograms(this.gpu.executor, Runnable::run, new AvelTransformCompiler(this.gpu.executor, Runnable::run, Map.of(), Map.of(), AvelGbufferLayout.defaults(), false, null), this.familyInjections, new AvelElementVariantSelector(null, element -> null), this.compileErrors::add, shader -> this.lifecycle.programFailed(shader));
    private final AvelPlanLifecycle lifecycle = new AvelPlanLifecycle(this.gpu.executor, this.programs, new AvelGraphEffects(), new AvelFrameResources(), AvelFrameExecutor.Listener.NONE, () -> List.of(SOLID), this.problems::add);

    @Test
    void failedProgramTurnsItsPassOffAndThePlanRecompilesWithoutIt() {
        AvelNativeGraph graph = nativeGraph(TWO_PASSES);
        this.programs.importNative(graph, AvelTestPrelude.HOST_UNIFORMS.blocks());
        this.gpu.isReadyAtOnce = true;
        this.gpu.failure = "avel fill fsh: 0:1: error: boom";
        this.gpu.failingLabel = "avel fill";
        this.lifecycle.load(graph.pipeline(), OVERWORLD);
        assertNull(this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.ALL, 0L));
        AvelPlanInstance instance = this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.ALL, 0L);
        assertNotNull(instance);
        assertEquals(List.of("final"), runNodes(instance.plan()));
        assertEquals(List.of("Programs failed to compile; passes turned off: fill"), this.problems);
        assertEquals(List.of("avel fill", "avel final"), this.gpu.labels());
        assertEquals(1, this.compileErrors.size());
    }

    @Test
    void runningPlanKeepsItsProgramsUntilTheNextPlanReplacesIt() {
        AvelPlanInstance first = this.run(DRAWN.formatted("1.0"));
        ChaosGpuPipeline drawn = terrain(first).pipeline();
        List<AvelFakeGpu.Pending> firstPrograms = List.copyOf(this.gpu.started);

        this.gpu.isReadyAtOnce = false;
        this.importGraph(DRAWN.formatted("0.5"));
        assertSame(first, this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.FRAME, 1L));
        assertSame(drawn, terrain(first).pipeline());
        this.lifecycle.endFrame();
        for (AvelFakeGpu.Pending program : firstPrograms) assertFalse(program.isClosed(), program.descriptor.label());

        for (AvelFakeGpu.Pending program : this.gpu.started) program.isReady = true;
        AvelPlanInstance second = this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.ALL, 2L);
        assertNotSame(first, second);
        assertNotSame(drawn, terrain(second).pipeline());
        this.lifecycle.endFrame();
        for (AvelFakeGpu.Pending program : this.gpu.started) assertEquals(firstPrograms.contains(program), program.isClosed(), program.descriptor.label());
        assertEquals(List.of(), this.compileErrors);
    }

    @Test
    void elementSetChosenWhileTheNextPlanCompilesWaitsForIt() {
        AvelPlanInstance first = this.run(DRAWN.formatted("1.0"));
        this.gpu.isReadyAtOnce = false;
        this.importGraph(TWO_PASSES);
        assertSame(first, this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.FRAME, 1L));
        assertEquals(0, this.lifecycle.elementSet(1, AvelPlanLifecycle.Budget.FRAME));
        for (AvelFakeGpu.Pending program : this.gpu.started) program.isReady = true;
        this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.ALL, 2L);
        assertEquals(1, this.lifecycle.elementSet(1, AvelPlanLifecycle.Budget.ALL));
    }

    @Test
    void conditionalInjectionReachesAndLeavesAGeometryClassAlreadyDrawn() {
        AvelPlanInstance instance = this.run(DRAWN.formatted("1.0"));
        ChaosGpuPipeline still = terrain(instance).pipeline();
        this.isWaving = true;
        this.familyInjections.selectForFrame();
        assertNotSame(still, terrain(instance).pipeline());
        this.isWaving = false;
        this.familyInjections.selectForFrame();
        assertSame(still, terrain(instance).pipeline());
    }

    private AvelPlanInstance run(String source) {
        this.gpu.isReadyAtOnce = true;
        this.importGraph(source);
        AvelPlanInstance instance = this.lifecycle.beginFrame(AvelPlanLifecycle.Budget.ALL, 0L);
        this.lifecycle.endFrame();
        return instance;
    }

    private void importGraph(String source) {
        AvelNativeGraph graph = nativeGraph(source);
        this.programs.importNative(graph, AvelTestPrelude.HOST_UNIFORMS.blocks());
        this.lifecycle.load(graph.pipeline(), OVERWORLD);
    }

    private static AvelDrawBinding terrain(AvelPlanInstance instance) {
        return instance.binding().segmentDraw(AvelGraphAnchor.OPAQUE_TERRAIN, SOLID, 0);
    }

    private static List<String> runNodes(AvelFramePlan plan) {
        List<String> nodes = new ArrayList<>();
        for (AvelPlanStep step : plan.steps()) {
            if (step instanceof AvelPlanStep.Run run) nodes.add(run.node().id());
        }
        return nodes;
    }

    private static AvelNativeGraph nativeGraph(String source) {
        Map<String, String> sources = Map.of("main.avsl", source);
        AvelShaderSession session = new AvelShaderSession(path -> path.equals(AvelHostPrelude.PATH) ? AvelTestPrelude.text() : sources.get(path), List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null)));
        AvelShaderSession.Result checked = session.check("main.avsl");
        assertEquals(List.of(), checked.problems());
        return new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checked, Map.of(), OVERWORLD);
    }

    private record WavingTerrain(AvelShaderInjection injection) implements AvelInjectionProvider {
        @Override
        public String id() {
            return "test";
        }

        @Override
        public Set<AvelProgramFamily> families() {
            return Set.of(AvelProgramFamily.TERRAIN);
        }

        @Override
        public AvelShaderInjection injection(AvelProgramFamily family, boolean isShadowPass) {
            return this.injection;
        }
    }
}

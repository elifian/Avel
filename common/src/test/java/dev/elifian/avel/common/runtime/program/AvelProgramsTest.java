package dev.elifian.avel.common.runtime.program;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelNativeGraph;
import dev.elifian.avel.common.pack.graph.AvelNativeGraphLoader;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class AvelProgramsTest {
    private static final String VERTEX = "#version 330 compatibility\nout vec2 texcoord;\nvoid main() { gl_Position = ftransform(); texcoord = gl_MultiTexCoord0.xy; }\n";
    private static final String FRAGMENT = "#version 330 compatibility\nuniform sampler2D colortex0;\nin vec2 texcoord;\n/* DRAWBUFFERS:2 */\nlayout(location = 0) out vec4 color;\nvoid main() { color = texture(colortex0, texcoord)%s; }\n";
    private static final String NATIVE = "target sceneTex : RGBA16F;\n"
            + "pass terrain draws(terrain_solid) {\n    vertex { position = vertex.position; }\n    fragment { sceneTex = vec4(1.0); }\n}\n"
            + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";
    private static final String TEXTURED = "target sceneTex : RGBA16F;\n"
            + "pass terrain draws(terrain_solid) {\n    vertex { out vec2 uv = vertex.uv0; position = vertex.position; }\n    fragment { sceneTex = vec4(uv, 0.0, 1.0); }\n}\n"
            + "pass final {\n    fragment { screen.color = texture(sceneTex, screen.uv); }\n}\n";
    private static final AvelGraphShader COMPOSITE = new AvelGraphShader("composite", "");

    private final AvelFakeGpu gpu = new AvelFakeGpu();
    private final List<String> problems = new ArrayList<>();
    private final List<AvelGraphShader> failedShaders = new ArrayList<>();
    private final AvelFamilyInjections familyInjections = new AvelFamilyInjections(List.of());
    private final AvelPrograms programs = new AvelPrograms(this.gpu.executor, Runnable::run, new AvelTransformCompiler(this.gpu.executor, Runnable::run, Map.of(), Map.of(), AvelGbufferLayout.defaults(), false, null), this.familyInjections, new AvelElementVariantSelector(null, element -> null), this.problems::add, this.failedShaders::add);

    private static AvelProgramSource composite(String tint) {
        return AvelProgramSource.synthetic(AvelDimension.ROOT, AvelProgramKind.COMPOSITE, Map.of(AvelShaderStage.VERTEX, VERTEX, AvelShaderStage.FRAGMENT, FRAGMENT.formatted(tint)));
    }

    private static AvelNativeGraph nativeGraph(String source) {
        Map<String, String> sources = Map.of("main.avsl", source);
        AvelShaderSession session = new AvelShaderSession(path -> path.equals(AvelHostPrelude.PATH) ? AvelTestPrelude.text() : sources.get(path), List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null)));
        AvelShaderSession.Result checked = session.check("main.avsl");
        assertEquals(List.of(), checked.problems());
        return new AvelNativeGraphLoader(AvelShaderTarget.GLSL_450).load(checked, Map.of(), "minecraft:overworld");
    }

    private static AvelGraphShader shader(AvelNativeGraph graph, String program) {
        for (AvelGraphShader shader : graph.programs().keySet()) {
            if (shader.program().equals(program)) return shader;
        }
        throw new AssertionError("no program " + program + " in " + graph.programs().keySet());
    }

    @Test
    void irisPassLinksOnlyAfterItsPipelineIsReadyAndDeclaresItsSamplers() {
        this.programs.register(COMPOSITE, composite(""), Map.of("colortex0", AvelIrisGraphImporter.colorTarget(0)), List.of());
        AvelGraphProgram program = this.programs.program(COMPOSITE);
        assertNull(program.pass(0));
        assertNull(program.pass(0));
        assertEquals(1, this.gpu.started.size());
        this.gpu.started.get(0).isReady = true;
        AvelProgramVariant.Linked linked = assertInstanceOf(AvelProgramVariant.Linked.class, program.pass(0));
        assertSame(linked, program.pass(0));
        assertEquals(List.of(AvelIrisGraphImporter.colorTarget(2)), linked.colorOutputs());
        assertEquals(List.of(AvelIrisGraphImporter.colorTarget(0), AvelFrameLayout.BLOCK_NAME), linked.slots().stream().map(AvelSlotDeclaration::name).toList());
        AvelSlotDeclaration slot = linked.slots().get(0);
        assertEquals(ChaosGpuBindings.Kind.TEXTURE_2D, slot.kind());
        assertEquals(AvelSlotDeclaration.ASSIGNED, slot.binding());
        assertFalse(slot.writes());
        assertEquals(1, this.gpu.started.size());
    }

    @Test
    void failedProgramIsReportedOnceAndDisabledOnce() {
        this.gpu.failure = "avel composite fsh: 0:6: error: boom";
        this.programs.register(COMPOSITE, composite(""), Map.of("colortex0", AvelIrisGraphImporter.colorTarget(0)), List.of());
        AvelGraphProgram program = this.programs.program(COMPOSITE);
        assertNull(program.pass(0));
        this.gpu.started.get(0).isReady = true;
        AvelProgramVariant.Failed failed = assertInstanceOf(AvelProgramVariant.Failed.class, program.pass(0));
        assertEquals("composite", failed.program());
        assertInstanceOf(AvelProgramVariant.Failed.class, program.pass(0));
        AvelDrawKey key = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, AvelVertexLayouts.fullscreen(), AvelAlphaTest.OFF, List.of(), true, true);
        assertNull(program.draw(key, 0, false));
        this.gpu.started.get(1).isReady = true;
        assertInstanceOf(AvelProgramVariant.Failed.class, program.draw(key, 0, false));
        assertEquals(1, this.problems.size());
        assertTrue(this.problems.get(0).contains("boom"), this.problems.get(0));
        assertEquals(List.of(COMPOSITE), this.failedShaders);
    }

    @Test
    void failureOfASupersededProgramDoesNotDisableItsSuccessor() {
        this.gpu.failure = "avel composite fsh: 0:6: error: boom";
        this.programs.register(COMPOSITE, composite(""), Map.of("colortex0", AvelIrisGraphImporter.colorTarget(0)), List.of());
        AvelGraphProgram superseded = this.programs.program(COMPOSITE);
        assertNull(superseded.pass(0));
        this.programs.register(COMPOSITE, composite(" * 0.5"), Map.of("colortex0", AvelIrisGraphImporter.colorTarget(0)), List.of());
        this.gpu.started.get(0).isReady = true;
        assertInstanceOf(AvelProgramVariant.Failed.class, superseded.pass(0));
        assertEquals(List.of(), this.problems);
        assertEquals(List.of(), this.failedShaders);
        assertEquals(List.of(superseded), this.programs.takeSuperseded());
        assertEquals(List.of(), this.programs.takeSuperseded());
    }

    @Test
    void nativeWarmupCompilesThePlanInOrderAndLinksReflectedSlots() {
        AvelNativeGraph graph = nativeGraph(NATIVE);
        this.programs.importNative(graph, AvelTestPrelude.HOST_UNIFORMS.blocks());
        AvelDrawKey key = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, AvelVertexLayouts.fullscreen(), AvelAlphaTest.OFF, List.of(), true, true);
        this.gpu.isReadyAtOnce = true;
        this.programs.warmup(graph.plan(), List.of(key), 0).compileAll();
        assertEquals(List.of("avel terrain", "avel final"), this.gpu.labels());
        AvelProgramVariant.Linked fullscreen = assertInstanceOf(AvelProgramVariant.Linked.class, this.programs.program(shader(graph, "final")).pass(0));
        assertEquals(List.of(AvelHostGraphIds.OUTPUT), fullscreen.colorOutputs());
        AvelSlotDeclaration slot = fullscreen.slots().get(0);
        assertEquals("sceneTex", slot.name());
        assertEquals(ChaosGpuBindings.Kind.TEXTURE_2D, slot.kind());
        assertTrue(slot.binding() >= 0);
        assertTrue(this.gpu.started.get(1).descriptor.vertex().text().contains("gl_VertexID"));
        AvelProgramVariant.Linked terrain = assertInstanceOf(AvelProgramVariant.Linked.class, this.programs.program(shader(graph, "terrain")).draw(key, 0, false));
        assertEquals(List.of("sceneTex"), terrain.colorOutputs());
        assertEquals(2, this.gpu.started.size());
    }

    @Test
    void nativeDrawLinksOncePerElementListAndFoldsInputsTheFormatLacks() {
        AvelNativeGraph graph = nativeGraph(TEXTURED);
        this.programs.importNative(graph, AvelTestPrelude.HOST_UNIFORMS.blocks());
        this.gpu.isReadyAtOnce = true;
        AvelGraphProgram terrain = this.programs.program(shader(graph, "terrain"));
        AvelVertexLayout block = AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV2", "Normal"));
        AvelDrawKey solid = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, block, AvelAlphaTest.OFF, List.of(), true, true);
        AvelDrawKey cutout = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, block, AvelAlphaTest.parse("GREATER 0.1"), List.of(), true, true);
        AvelDrawKey untextured = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, AvelVertexLayouts.vanilla(List.of("Position", "Color")), AvelAlphaTest.OFF, List.of(), true, true);
        AvelProgramVariant first = assertInstanceOf(AvelProgramVariant.Linked.class, terrain.draw(solid, 0, false));
        assertSame(first, terrain.draw(cutout, 0, false));
        assertNotSame(first, terrain.draw(untextured, 0, false));
        assertEquals(2, this.gpu.started.size());
        assertTrue(this.gpu.started.get(0).descriptor.vertex().text().contains("layout(location = 2) in vec2 avel_attribute_UV0;"), this.gpu.started.get(0).descriptor.vertex().text());
        assertFalse(this.gpu.started.get(1).descriptor.vertex().text().contains("avel_attribute_UV0"), this.gpu.started.get(1).descriptor.vertex().text());
    }

    @Test
    void nativeDrawBindsTheHostBlocksItReadsAndLinksPerAlphaTestOnlyWhenItReadsIt() {
        AvelNativeGraph graph = nativeGraph("""
                option live float TINT = 0.5 range(0.0, 1.0, 0.1);
                target sceneTex : RGBA16F;
                pass terrain draws(terrain_solid) {
                    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }
                    fragment {
                        if (fragment.alphaTested) discard;
                        sceneTex = vec4(TINT);
                    }
                }
                pass final {
                    fragment { screen.color = texture(sceneTex, screen.uv); }
                }
                """);
        List<Option> live = graph.modules().stream().flatMap(module -> module.options().stream()).filter(Option::isLive).toList();
        this.programs.importNative(graph, List.of(AvelHostBlock.FRAME, AvelHostBlock.liveOptions(live)));
        this.gpu.isReadyAtOnce = true;
        AvelGraphProgram terrain = this.programs.program(shader(graph, "terrain"));
        AvelVertexLayout block = AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV2", "Normal"));
        AvelDrawKey solid = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, block, AvelAlphaTest.OFF, List.of(), true, true);
        AvelDrawKey cutout = AvelDrawKey.of(AvelGraphGeometry.TERRAIN_SOLID, AvelProgramFamily.TERRAIN, null, block, AvelAlphaTest.CUTOUT, List.of(), true, true);
        AvelProgramVariant.Linked drawn = assertInstanceOf(AvelProgramVariant.Linked.class, terrain.draw(solid, 0, false));
        assertEquals(List.of("AvelFrame", "AvelOptions"), drawn.slots().stream().map(AvelSlotDeclaration::name).toList());
        assertEquals(List.of(ChaosGpuBindings.Kind.UNIFORM, ChaosGpuBindings.Kind.UNIFORM), drawn.slots().stream().map(AvelSlotDeclaration::kind).toList());
        assertNotSame(drawn, terrain.draw(cutout, 0, false));
        assertTrue(this.gpu.started.get(0).descriptor.fragment().text().contains("avel_alphaTested = false;"));
        assertTrue(this.gpu.started.get(1).descriptor.fragment().text().contains("avel_alphaTested = true;"));
    }
}

package dev.elifian.avel.common.shader.emit;

import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.FLOAT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC4;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.assign;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.at;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.binary;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtin;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtinCall;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.construct;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.declare;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.entry;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.evaluate;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.global;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.integer;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.local;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.main;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.module;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.number;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.ref;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.resource;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.swizzle;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.unary;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.host.AvelHostUniforms;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.List;
import org.junit.jupiter.api.Test;

final class AvelShaderEmitterTest {
    private static AvelLinkedShader sample(String entry, boolean isVulkan) {
        return AvelShaderLinker.link(AvelShaderSamples.modules(), entry, AvelShaderSamples.specialization(isVulkan));
    }

    private static AvelEmittedShader emitSample(String entry, AvelShaderTarget target) {
        return AvelShaderSamples.emit(entry, target);
    }

    private static int lineOf(AvelEmittedShader shader, String fragment) {
        String[] lines = shader.text().split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].contains(fragment)) return i + 1;
        }
        throw new AssertionError(fragment + " not in\n" + shader.text());
    }

    @Test
    void missingFeaturesNameTheEntryAndWhatItNeeds() {
        AvelShaderCapabilityException exception = assertThrows(AvelShaderCapabilityException.class, () -> AvelShaderEmitter.emit(List.of(sample(AvelShaderSamples.PARTICLES, false)), AvelShaderTarget.GLSL_410, AvelTestPrelude.HOST_UNIFORMS));
        assertEquals(List.of(AvelShaderFeature.COMPUTE, AvelShaderFeature.STORAGE_BUFFER, AvelShaderFeature.IMAGE), exception.missing());
        assertTrue(exception.getMessage().contains(AvelShaderSamples.PARTICLES), exception.getMessage());
        assertTrue(exception.getMessage().contains("compute shaders (GLSL 430)"), exception.getMessage());
        assertEquals(List.of(AvelShaderFeature.SHADER5), AvelShaderEmitter.missingFeatures(sample(AvelShaderSamples.GATHER, false), AvelShaderTarget.GLSL_330));
        assertEquals(List.of(AvelShaderFeature.TESSELLATION), AvelShaderEmitter.missingFeatures(sample(AvelShaderSamples.TESS_CONTROL, false), AvelShaderTarget.GLSL_330));
    }

    @Test
    void specializationConstantsNeedVulkan() {
        AvelShaderCapabilityException exception = assertThrows(AvelShaderCapabilityException.class, () -> AvelShaderEmitter.emit(List.of(sample(AvelShaderSamples.GRADE, true)), AvelShaderTarget.GLSL_450, AvelTestPrelude.HOST_UNIFORMS));
        assertEquals(List.of(AvelShaderFeature.SPECIALIZATION_CONSTANT), exception.missing());
        assertTrue(exception.getMessage().contains("Vulkan only"), exception.getMessage());
        String vulkan = emitSample(AvelShaderSamples.GRADE, AvelShaderTarget.VULKAN_450).text();
        assertTrue(vulkan.contains("layout(constant_id = 0) const float SHADOW_SOFTNESS = 0.5;"), vulkan);
    }

    @Test
    void targetsBelow420LeaveBindingsToTheRuntime() {
        AvelEmittedShader low = emitSample(AvelShaderSamples.SCENE_FRAGMENT, AvelShaderTarget.GLSL_330);
        assertFalse(low.text().contains("binding"), low.text());
        assertTrue(low.text().contains("\nuniform sampler2D albedo;"), low.text());
        assertTrue(low.text().contains("\nflat in int avel_io_material;"), low.text());
        assertEquals(0, low.reflection().resource(AvelShaderSamples.ALBEDO.id()).binding());
        AvelEmittedShader high = emitSample(AvelShaderSamples.SCENE_FRAGMENT, AvelShaderTarget.GLSL_450);
        assertTrue(high.text().contains("layout(binding = 0) uniform sampler2D albedo;"), high.text());
        assertTrue(high.text().contains("\nflat in int avel_io_material;"), high.text());
        assertTrue(high.text().contains("layout(std140, binding = 0) uniform Camera {"), high.text());
    }

    @Test
    void hostUniformsAreReadFromTheirBlockAndAreZeroOutsideAny() {
        AvelHostUniforms tested = new AvelHostUniforms(List.of(AvelHostBlock.liveOptions(List.of(AvelShaderSamples.EXPOSURE))), true);
        List<AvelLinkedShader> scene = AvelShaderSamples.link(List.of(AvelShaderSamples.SCENE_VERTEX, AvelShaderSamples.SCENE_FRAGMENT), AvelShaderTarget.VULKAN_450);
        String vulkan = AvelShaderEmitter.emit(scene, AvelShaderTarget.VULKAN_450, tested).get(1).text();
        assertTrue(vulkan.contains("uniform AvelOptions {\n    float EXPOSURE;\n} avel_options;"), vulkan);
        assertTrue(vulkan.contains("avel_options.EXPOSURE"), vulkan);
        assertTrue(vulkan.contains("const float frameTime_2 = float(0);"), vulkan);
        assertTrue(vulkan.contains("const bool avel_alphaTested = true;"), vulkan);
        assertTrue(vulkan.contains("layout(location = 2) flat in int avel_io_material;"), vulkan);
        String low = AvelShaderEmitter.emit(scene, AvelShaderTarget.GLSL_330, tested.withAlphaTest(false)).get(1).text();
        assertTrue(low.contains("layout(std140) uniform AvelOptions {"), low);
        assertTrue(low.contains("const bool avel_alphaTested = false;"), low);
    }

    @Test
    void screenAndFarProgramsReadTheProjectionOfTheirOwnDepth() {
        assertEquals("gbufferProjectionInverse", AvelHostBlock.FRAME.read("@avel/prelude.avsl:gbufferProjectionInverse"));
        assertEquals("avelSceneProjectionInverse", AvelHostBlock.FRAME_OF_SCREEN.read("@avel/prelude.avsl:gbufferProjectionInverse"));
        assertEquals("projectionMatrixInverse", AvelHostBlock.FRAME_OF_FAR_GEOMETRY.read("@avel/prelude.avsl:gbufferProjectionInverse"));
        assertEquals("near", AvelHostBlock.FRAME_OF_SCREEN.read("@avel/prelude.avsl:near"));
    }

    @Test
    void stagesOfOneProgramShareBindingsAndNames() {
        List<AvelShaderReflection> gl = AvelShaderReflector.reflect(AvelShaderSamples.link(List.of(AvelShaderSamples.SCENE_VERTEX, AvelShaderSamples.SCENE_FRAGMENT), AvelShaderTarget.GLSL_450), AvelShaderTarget.GLSL_450);
        assertEquals(0, gl.get(0).resource(AvelShaderSamples.CAMERA.id()).binding());
        assertEquals(0, gl.get(1).resource(AvelShaderSamples.CAMERA.id()).binding());
        assertEquals(0, gl.get(1).resource(AvelShaderSamples.ALBEDO.id()).binding());
        List<AvelShaderReflection> vulkan = AvelShaderReflector.reflect(AvelShaderSamples.link(List.of(AvelShaderSamples.SCENE_VERTEX, AvelShaderSamples.SCENE_FRAGMENT), AvelShaderTarget.VULKAN_450), AvelShaderTarget.VULKAN_450, List.of(AvelHostBlock.liveOptions(List.of(AvelShaderSamples.EXPOSURE))));
        AvelShaderReflection vertex = vulkan.get(0);
        AvelShaderReflection fragment = vulkan.get(1);
        assertEquals(0, vertex.resource(AvelShaderSamples.CAMERA.id()).binding());
        assertEquals(0, fragment.resource(AvelShaderSamples.CAMERA.id()).binding());
        assertEquals(1, fragment.resource(AvelShaderSamples.ALBEDO.id()).binding());
        assertEquals(1, vertex.hostBlocks().size());
        assertEquals(vertex.hostBlocks(), fragment.hostBlocks());
        assertEquals(List.of("EXPOSURE"), vertex.uniforms().stream().map(AvelShaderReflection.Uniform::name).toList());
        /* Only the prelude's own uniform may take the name of a frame block member. */
        assertEquals(List.of("frameTime_2", "EXPOSURE", "avel_alphaTested"), fragment.uniforms().stream().map(AvelShaderReflection.Uniform::name).toList());
    }

    @Test
    void parenthesesFollowPrecedenceAndAssociativity() {
        Local a = local(0, "a", FLOAT);
        Local b = local(1, "b", FLOAT);
        Local c = local(2, "c", FLOAT);
        Local grouped = local(3, "grouped", FLOAT);
        Local natural = local(4, "natural", FLOAT);
        Local rightNested = local(5, "rightNested", FLOAT);
        Local negated = local(6, "negated", FLOAT);
        Resource out = resource("pack", "out", ResourceKind.TARGET, AvelShaderSamples.SAMPLER_2D, "rgba8");
        AvelShaderModule pack = module("pack").resources(out).entries(entry("pass/math/fragment", Stage.FRAGMENT, List.of(), List.of(), List.of(new Output(out.id(), VEC4, 0)), main("pack", declare(a, builtinCall("sin", FLOAT, swizzle(builtin("fragment.coord", VEC4), "x", FLOAT))), declare(b, number(2)), declare(c, number(3)), declare(grouped, binary(BinaryOperator.MULTIPLY, binary(BinaryOperator.ADD, ref(a), ref(b), FLOAT), ref(c), FLOAT)), declare(natural, binary(BinaryOperator.ADD, ref(a), binary(BinaryOperator.MULTIPLY, ref(b), ref(c), FLOAT), FLOAT)), declare(rightNested, binary(BinaryOperator.SUBTRACT, ref(a), binary(BinaryOperator.SUBTRACT, ref(b), ref(c), FLOAT), FLOAT)), declare(negated, unary(UnaryOperator.NEGATE, unary(UnaryOperator.NEGATE, ref(a)))), evaluate(assign(global(out.id(), VEC4), construct(VEC4, ref(grouped), ref(natural), ref(rightNested), ref(negated))))))).build();
        String text = AvelShaderEmitter.emit(List.of(AvelShaderLinker.link(List.of(pack), "pass/math/fragment", AvelShaderSpecialization.DEFAULTS)), AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS).get(0).text();
        assertTrue(text.contains("float grouped = (a + b) * c;"), text);
        assertTrue(text.contains("float natural = a + b * c;"), text);
        assertTrue(text.contains("float rightNested = a - (b - c);"), text);
        assertTrue(text.contains("float negated = -(-a);"), text);
    }

    @Test
    void sourceMapLeadsEmittedLinesBackToStatements() {
        AvelEmittedShader shader = emitSample(AvelShaderSamples.SCENE_FRAGMENT, AvelShaderTarget.GLSL_450);
        AvelShaderSourceMap map = shader.sourceMap();
        assertNull(map.locate(1));
        assertEquals(AvelShaderSamples.DISCARD_LOCATION, map.locate(lineOf(shader, "discard;")));
        assertEquals(AvelShaderSamples.FOR_LOCATION, map.locate(lineOf(shader, "for (int i = 0;")));
        int resultLine = lineOf(shader, "avel_out_result = ");
        assertEquals(at(AvelShaderSamples.RESULT_LINE), map.locate(resultLine));
        assertNull(map.locate(shader.text().split("\n").length + 5));
        String at = "(at test.avsl:" + AvelShaderSamples.RESULT_LINE + ")";
        assertTrue(map.annotate("0:" + resultLine + "(12): error: type mismatch").endsWith(at));
        assertTrue(map.annotate("0(" + resultLine + ") : error C1008: undefined variable").endsWith(at));
        assertTrue(map.annotate("warning: none\nERROR: 0:" + resultLine + ": 'x' : undeclared identifier").endsWith(at));
        assertEquals("ERROR: 0:1: version", map.annotate("ERROR: 0:1: version"));
    }

    @Test
    void structsComeBeforeTheStructsAndFunctionsUsingThem() {
        String text = emitSample(AvelShaderSamples.SCENE_FRAGMENT, AvelShaderTarget.GLSL_330).text();
        assertTrue(text.indexOf("struct Light {") < text.indexOf("struct Surface {"), text);
        assertTrue(text.indexOf("struct Light {") < text.indexOf("vec3 Light_shade(Light this_2) {"), text);
        assertTrue(text.indexOf("struct Surface {") < text.indexOf("surfaceUv("), text);
    }

    @Test
    void scalarSwizzlesBecomeConstructorsBelow420() {
        String text = emitSample(AvelShaderSamples.SCENE_FRAGMENT, AvelShaderTarget.GLSL_330).text();
        assertTrue(text.contains("vec3 spread = vec3(grey);"), text);
        assertTrue(text.contains("? grey : 0.0"), text);
    }

    @Test
    void imagesNeedAGlslFormat() {
        Resource image = resource("pack", "broken", ResourceKind.IMAGE, AvelShaderSamples.IMAGE_2D, "rgb8");
        AvelShaderModule pack = module("pack").resources(image).entries(entry("pass/broken/compute", Stage.COMPUTE, List.of(), List.of(), List.of(), main("pack", evaluate(builtinCall("imageStore", AvelShaderType.VOID, global(image.id(), AvelShaderSamples.IMAGE_2D), construct(AvelShaderSamples.IVEC2, integer(0)), construct(VEC4, number(1))))))).build();
        AvelLinkedShader linked = AvelShaderLinker.link(List.of(pack), "pass/broken/compute", AvelShaderSpecialization.DEFAULTS);
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> AvelShaderEmitter.emit(List.of(linked), AvelShaderTarget.GLSL_450, AvelTestPrelude.HOST_UNIFORMS));
        assertTrue(exception.getMessage().contains("rgb8"), exception.getMessage());
    }
}

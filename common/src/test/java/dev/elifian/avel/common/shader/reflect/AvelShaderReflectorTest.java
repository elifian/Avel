package dev.elifian.avel.common.shader.reflect;

import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.AT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.BOOL;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.FLOAT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.INT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.UINT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC2;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC3;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC4;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.assign;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtin;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtinCall;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.declare;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.entry;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.evaluate;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.field;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.global;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.integer;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.interpolant;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.local;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.main;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.member;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.module;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.number;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.option;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.resource;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.struct;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.Access;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class AvelShaderReflectorTest {
    private static final Opaque SAMPLER_2D = Opaque.of(Kind.SAMPLER, Scalar.FLOAT, Dimension.D2, false, false);
    private static final Opaque IMAGE_2D = Opaque.of(Kind.IMAGE, Scalar.FLOAT, Dimension.D2, false, false);
    private static final Numeric IVEC2 = Numeric.vector(Scalar.INT, 2);
    private static final String FRAGMENT = "pass/grade/fragment";

    private static Construct construct(AvelShaderType type, double value) {
        return new Construct(type, List.of(number(value)), AT);
    }

    private static Construct constructInt(AvelShaderType type, long value) {
        return new Construct(type, List.of(integer(value)), AT);
    }

    private static AvelLinkedShader link(String entry, AvelShaderModule module) {
        return AvelShaderLinker.link(List.of(module), entry, AvelShaderSpecialization.DEFAULTS);
    }

    private static AvelLinkedShader fragmentWithEveryResourceKind() {
        Resource albedo = resource("pack", "albedo", ResourceKind.TEXTURE, SAMPLER_2D, "");
        Resource scene = resource("pack", "scene", ResourceKind.TARGET, SAMPLER_2D, "rgba16f");
        Resource result = resource("pack", "result", ResourceKind.TARGET, SAMPLER_2D, "rgba16f");
        Struct cameraBlock = struct("pack", "Camera", member("view", Numeric.matrix(4, 4)), member("eye", VEC3));
        Resource camera = resource("pack", "Camera", ResourceKind.UNIFORM_BLOCK, cameraBlock, "");
        Struct lightsBlock = struct("pack", "Lights", member("count", UINT), member("data", new Array(VEC4, 0)));
        Resource lights = resource("pack", "Lights", ResourceKind.STORAGE_BUFFER, lightsBlock, "");
        Resource history = resource("pack", "history", ResourceKind.IMAGE, IMAGE_2D, "rgba16f");
        Resource time = resource("host", "time", ResourceKind.UNIFORM, FLOAT, "");
        Option exposure = option("pack", "EXPOSURE", number(1), true);
        List<Statement> body = new ArrayList<>();
        body.add(evaluate(builtinCall("texture", VEC4, global(albedo.id(), SAMPLER_2D), construct(VEC2, 0.5))));
        body.add(evaluate(builtinCall("texture", VEC4, global(scene.id(), SAMPLER_2D), construct(VEC2, 0.5))));
        body.add(evaluate(assign(global(result.id(), VEC4), construct(VEC4, 1))));
        body.add(evaluate(field(global(camera.id(), cameraBlock), "eye", VEC3)));
        body.add(evaluate(field(global(lights.id(), lightsBlock), "count", UINT)));
        body.add(evaluate(builtinCall("imageStore", AvelShaderType.VOID, global(history.id(), IMAGE_2D), constructInt(IVEC2, 0), construct(VEC4, 0))));
        body.add(evaluate(global(time.id(), FLOAT)));
        body.add(evaluate(global(exposure.id(), FLOAT)));
        body.add(evaluate(builtin("fragment.alphaTested", BOOL)));
        AvelShaderModule pack = module("pack").resources(albedo, scene, result, camera, lights, history).options(exposure).entries(entry(FRAGMENT, Stage.FRAGMENT, List.of(), List.of(), List.of(new Output(result.id(), VEC4, 0)), main("pack", body))).build();
        return AvelShaderLinker.link(List.of(module("host").resources(time).build(), pack), FRAGMENT, AvelShaderSpecialization.DEFAULTS);
    }

    @Test
    void glNumbersBindingsPerKindAndListsHostUniformsByName() {
        AvelShaderReflection reflection = reflect(fragmentWithEveryResourceKind(), AvelShaderTarget.GLSL_450);
        assertEquals(0, reflection.resource(new SymbolId("pack", "albedo")).binding());
        assertEquals(1, reflection.resource(new SymbolId("pack", "scene")).binding());
        assertEquals(0, reflection.resource(new SymbolId("pack", "Camera")).binding());
        assertEquals(0, reflection.resource(new SymbolId("pack", "Lights")).binding());
        assertEquals(0, reflection.resource(new SymbolId("pack", "history")).binding());
        assertEquals(-1, reflection.resource(new SymbolId("pack", "albedo")).set());
        AvelShaderReflection.Resource result = reflection.resource(new SymbolId("pack", "result"));
        assertEquals(-1, result.binding());
        assertEquals(Access.WRITE, result.access());
        assertEquals(Access.READ, reflection.resource(new SymbolId("pack", "Lights")).access());
        assertEquals(Access.WRITE, reflection.resource(new SymbolId("pack", "history")).access());
        assertEquals(64, reflection.resource(new SymbolId("pack", "Camera")).layout().member("eye").offset());
        assertEquals(List.of("time", "EXPOSURE", "avel_alphaTested"), reflection.uniforms().stream().map(AvelShaderReflection.Uniform::name).toList());
        assertEquals(List.of("host:time", "pack:EXPOSURE", "fragment.alphaTested"), reflection.uniforms().stream().map(AvelShaderReflection.Uniform::source).toList());
        assertEquals(List.of(), reflection.hostBlocks());
        assertEquals(Set.of(AvelShaderFeature.STORAGE_BUFFER, AvelShaderFeature.IMAGE, AvelShaderFeature.FRAGMENT_STORES), reflection.features());
        assertEquals(List.of(new AvelShaderReflection.FragmentOutput("pack:result", "avel_out_result", VEC4, 0)), reflection.fragmentOutputs());
    }

    @Test
    void vulkanSharesOneSetAndBindsHostBlocksAfterTheResources() {
        AvelHostBlock options = AvelHostBlock.liveOptions(List.of(option("pack", "EXPOSURE", number(1), true)));
        AvelShaderReflection reflection = AvelShaderReflector.reflect(List.of(fragmentWithEveryResourceKind()), AvelShaderTarget.VULKAN_450, List.of(AvelHostBlock.FRAME, options)).get(0);
        List<String> bound = reflection.resources().stream().filter(resource -> resource.binding() >= 0).map(resource -> resource.name() + "=" + resource.set() + "." + resource.binding()).toList();
        assertEquals(List.of("albedo=0.0", "scene=0.1", "Camera=0.2", "Lights=0.3", "history=0.4"), bound);
        assertEquals(List.of(new AvelShaderReflection.HostBlock(options, 5)), reflection.hostBlocks());
    }

    private static AvelShaderReflection reflect(AvelLinkedShader shader, AvelShaderTarget target) {
        return AvelShaderReflector.reflect(List.of(shader), target).get(0);
    }

    @Test
    void consumerInputsTakeTheProducerLocations() {
        Local uv = local(0, "uv", VEC2);
        Local basis = local(1, "basis", Numeric.matrix(3, 3));
        Local material = local(2, "material", INT);
        Interpolant flat = new Interpolant(material, Interpolation.FLAT, false);
        List<Statement> vertexBody = new ArrayList<>();
        vertexBody.add(declare(uv, construct(VEC2, 0)));
        vertexBody.add(declare(basis, construct(Numeric.matrix(3, 3), 1)));
        vertexBody.add(declare(material, integer(3)));
        Local fragmentMaterial = local(0, "material", INT);
        Local fragmentUv = local(1, "uv", VEC2);
        AvelShaderModule pack = module("pack").entries(entry("pass/grade/vertex", Stage.VERTEX, List.of(), List.of(interpolant(uv), interpolant(basis), flat), List.of(), main("pack", vertexBody)), entry(FRAGMENT, Stage.FRAGMENT, List.of(new Interpolant(fragmentMaterial, Interpolation.FLAT, false), interpolant(fragmentUv)), List.of(), List.of(), main("pack", List.of())), entry("pass/other/fragment", Stage.FRAGMENT, List.of(interpolant(local(0, "depth", FLOAT))), List.of(), List.of(), main("pack", List.of()))).build();
        List<AvelLinkedShader> program = AvelShaderLinker.link(List.of(pack), List.of("pass/grade/vertex", FRAGMENT, "pass/other/fragment"), AvelShaderSpecialization.DEFAULTS);
        List<AvelShaderReflection> reflections = AvelShaderReflector.reflect(program.subList(0, 2), AvelShaderTarget.GLSL_410);
        AvelShaderReflection vertex = reflections.get(0);
        assertEquals(List.of(0, 1, 4), vertex.outputs().stream().map(AvelShaderReflection.Interpolant::location).toList());
        assertEquals(3, vertex.outputs().get(1).locationCount());
        assertEquals(List.of(4, 0), reflections.get(1).inputs().stream().map(AvelShaderReflection.Interpolant::location).toList());
        assertThrows(IllegalArgumentException.class, () -> AvelShaderReflector.reflect(List.of(program.get(0), program.get(2)), AvelShaderTarget.GLSL_410));
        assertThrows(IllegalArgumentException.class, () -> AvelShaderReflector.reflect(List.of(program.get(1), program.get(0)), AvelShaderTarget.GLSL_410));
    }

    @Test
    void perVertexStageArraysAreNotPartOfTheInterpolantType() {
        Local position = local(0, "worldPosition", new Array(VEC3, 0));
        Local level = local(1, "level", FLOAT);
        List<Statement> controlBody = new ArrayList<>();
        controlBody.add(declare(position, null));
        controlBody.add(declare(level, number(2)));
        AvelShaderModule pack = module("pack").entries(entry("pass/terrain/tess_control", Stage.TESS_CONTROL, List.of(), List.of(interpolant(position), new Interpolant(level, Interpolation.SMOOTH, true)), List.of(), main("pack", controlBody))).build();
        AvelShaderReflection control = reflect(link("pass/terrain/tess_control", pack), AvelShaderTarget.GLSL_450);
        assertEquals(VEC3, control.outputs().get(0).type());
        assertEquals(List.of(0, 1), control.outputs().stream().map(AvelShaderReflection.Interpolant::location).toList());
        assertEquals(Set.of(AvelShaderFeature.TESSELLATION), control.features());
    }

    @Test
    void vertexAttributesAreListedByLocationWhateverTheUseOrder() {
        List<Statement> body = new ArrayList<>();
        body.add(evaluate(builtin("vertex.uv0", VEC2)));
        body.add(evaluate(assign(builtin("position", VEC4), builtin("vertex.position", VEC4))));
        AvelShaderModule pack = module("pack").entries(entry("pass/grade/vertex", Stage.VERTEX, List.of(), List.of(), List.of(), main("pack", body))).build();
        AvelShaderReflection reflection = reflect(link("pass/grade/vertex", pack), AvelShaderTarget.GLSL_330);
        assertEquals(List.of("avel_attribute_Position@0", "avel_attribute_UV0@2"), reflection.vertexInputs().stream().map(input -> input.name() + "@" + input.location()).toList());
    }

    @Test
    void computeAtomicsReadAndWriteTheirBuffer() {
        Struct countersBlock = struct("pack", "Counters", member("hits", UINT));
        Resource counters = resource("pack", "Counters", ResourceKind.STORAGE_BUFFER, countersBlock, "");
        List<Statement> body = new ArrayList<>();
        body.add(evaluate(builtinCall("atomicAdd", UINT, field(global(counters.id(), countersBlock), "hits", UINT), new Literal(UINT, 1, AT))));
        AvelShaderModule pack = module("pack").resources(counters).entries(entry("pass/count/compute", Stage.COMPUTE, List.of(), List.of(), List.of(), main("pack", body))).build();
        AvelShaderReflection reflection = reflect(link("pass/count/compute", pack), AvelShaderTarget.GLSL_450);
        assertEquals(Access.READ_WRITE, reflection.resource(counters.id()).access());
        assertEquals(Set.of(AvelShaderFeature.COMPUTE, AvelShaderFeature.STORAGE_BUFFER), reflection.features());
        assertEquals(8, reflection.localSize()[0]);
    }

    @Test
    void specializationConstantsAreNumberedInOrderAndNeedVulkan() {
        Option first = option("pack", "FIRST", integer(2), false);
        Option second = option("pack", "SECOND", number(0.5), false);
        List<Statement> body = new ArrayList<>();
        body.add(evaluate(global(second.id(), FLOAT)));
        body.add(evaluate(global(first.id(), INT)));
        AvelShaderModule pack = module("pack").options(first, second).entries(entry(FRAGMENT, Stage.FRAGMENT, List.of(), List.of(), List.of(), main("pack", body))).build();
        AvelLinkedShader linked = AvelShaderLinker.link(List.of(pack), FRAGMENT, new AvelShaderSpecialization(Map.of(), Set.of(first.id(), second.id()), null));
        AvelShaderReflection reflection = reflect(linked, AvelShaderTarget.VULKAN_450);
        assertEquals(List.of("SECOND=0", "FIRST=1"), reflection.specializations().stream().map(constant -> constant.name() + "=" + constant.constantId()).toList());
        assertEquals(Set.of(AvelShaderFeature.SPECIALIZATION_CONSTANT), reflection.features());
    }

    @Test
    void builtinOutputsFollowTargetLocations() {
        Resource bloom = resource("pack", "bloom", ResourceKind.TARGET, SAMPLER_2D, "rgba16f");
        List<Statement> body = new ArrayList<>();
        body.add(evaluate(assign(builtin("screen.color", VEC4), construct(VEC4, 1))));
        body.add(evaluate(assign(global(bloom.id(), VEC4), construct(VEC4, 0))));
        AvelShaderModule pack = module("pack").resources(bloom).entries(entry(FRAGMENT, Stage.FRAGMENT, List.of(), List.of(), List.of(new Output(bloom.id(), VEC4, 1)), main("pack", body))).build();
        AvelShaderReflection reflection = reflect(link(FRAGMENT, pack), AvelShaderTarget.GLSL_330);
        assertEquals(List.of("avel_out_bloom@1", "avel_screen_color@2"), reflection.fragmentOutputs().stream().map(output -> output.name() + "@" + output.location()).toList());
    }
}

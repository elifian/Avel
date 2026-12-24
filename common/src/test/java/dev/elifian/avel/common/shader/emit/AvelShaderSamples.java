package dev.elifian.avel.common.shader.emit;

import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.AT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.BOOL;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.FLOAT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.INT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.UINT;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC2;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC3;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.VEC4;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.assign;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.at;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.binary;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.block;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.branch;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtin;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.builtinCall;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.call;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.compound;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.conditional;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.construct;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.declare;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.entry;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.evaluate;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.field;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.function;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.generic;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.global;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.index;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.integer;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.interpolant;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.local;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.main;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.member;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.module;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.number;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.option;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.parameter;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.ref;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.resource;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.ret;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.swizzle;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.unary;
import static dev.elifian.avel.common.shader.link.AvelShaderTestIr.unsigned;

import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Break;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Call;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Case;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Continue;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Discard;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.DoWhile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.For;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Qualifier;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Requirement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Switch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.While;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Parameter;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A small pack covering every stage, resource kind and statement form the backend emits, for compiler validation. Entry
 * names follow the front end: {@code pass/<name>/<stage>}, {@code layer/<name>/fragment}, {@code shader/<stage>}.
 */
final class AvelShaderSamples {
    static final String SCENE_VERTEX = "pass/scene/vertex";
    static final String SCENE_FRAGMENT = "pass/scene/fragment";
    static final String GRADE = "pass/grade/fragment";
    static final String GATHER = "pass/gather/fragment";
    static final String PARTICLES = "pass/particles/compute";
    static final String TESS_CONTROL = "pass/terrain/tess_control";
    static final String TESS_EVALUATION = "pass/terrain/tess_evaluation";
    static final String OUTLINE = "pass/outline/geometry";
    static final String CORE = "shader/fragment";
    static final String LAYER = "layer/menu/fragment";
    /** Entries in stage order; a value names the entry whose outputs the key's inputs read. */
    static final Map<String, String> UPSTREAM = Map.of(SCENE_FRAGMENT, SCENE_VERTEX, TESS_EVALUATION, TESS_CONTROL, OUTLINE, SCENE_VERTEX);
    static final List<String> ENTRIES = List.of(SCENE_VERTEX, SCENE_FRAGMENT, GRADE, GATHER, PARTICLES, TESS_CONTROL, TESS_EVALUATION, OUTLINE, CORE, LAYER);

    static final Opaque SAMPLER_2D = Opaque.of(Kind.SAMPLER, Scalar.FLOAT, Dimension.D2, false, false);
    static final Opaque IMAGE_2D = Opaque.of(Kind.IMAGE, Scalar.FLOAT, Dimension.D2, false, false);
    static final Numeric IVEC2 = Numeric.vector(Scalar.INT, 2);
    static final Numeric MAT4 = Numeric.matrix(4, 4);

    /** Source lines of statements the source map tests look up. */
    static final AvelShaderLocation FOR_LOCATION = at(30);
    static final AvelShaderLocation DISCARD_LOCATION = at(12);
    static final int RESULT_LINE = 77;
    static final Option SHADOW_SOFTNESS = option("pack", "SHADOW_SOFTNESS", number(0.5), false);

    private AvelShaderSamples() {
    }

    /** Vulkan reads {@link #SHADOW_SOFTNESS} as a specialization constant; GL targets fold it. */
    static AvelShaderSpecialization specialization(boolean isVulkan) {
        return isVulkan ? new AvelShaderSpecialization(Map.of(), Set.of(SHADOW_SOFTNESS.id()), null) : AvelShaderSpecialization.DEFAULTS;
    }

    static List<AvelShaderModule> modules() {
        return List.of(library(), host(), pack());
    }

    /** The entries of the program that ends with {@code entry}, in pipeline order. */
    static List<String> program(String entry) {
        List<String> program = new ArrayList<>();
        for (String stage = entry; stage != null; stage = UPSTREAM.get(stage)) program.add(0, stage);
        return program;
    }

    static List<AvelLinkedShader> link(List<String> program, AvelShaderTarget target) {
        return AvelShaderLinker.link(modules(), program, specialization(target.isVulkan));
    }

    /** Emits the program that ends with {@code entry} and returns the text of {@code entry}. */
    static AvelEmittedShader emit(String entry, AvelShaderTarget target) {
        List<AvelEmittedShader> program = AvelShaderEmitter.emit(link(program(entry), target), target, AvelTestPrelude.HOST_UNIFORMS);
        return program.get(program.size() - 1);
    }

    static Stage stage(String entry) {
        for (AvelShaderModule module : modules()) {
            for (Entry declared : module.entries()) {
                if (declared.name().equals(entry)) return declared.stage();
            }
        }
        throw new IllegalArgumentException(entry);
    }

    static final Struct LIGHT = new Struct("lib", "Light", List.of(member("color", VEC3), member("intensity", FLOAT)), List.of("lib:Shaded"));
    static final Struct SURFACE = new Struct("lib", "Surface", List.of(member("light", LIGHT), member("uvs", new Array(VEC2, 2))), List.of());
    static final Constant WEIGHTS = new Constant(new SymbolId("lib", "WEIGHTS"), new Array(FLOAT, 3), construct(new Array(FLOAT, 3), number(0.25), number(0.5), number(0.25)), AT);
    static final Parameter T = new Parameter("T", List.of());
    private static final Local SATURATE_VALUE = local(0, "value", T);
    static final Function SATURATE = generic("lib", "saturateAll", List.of(T), T, List.of(SATURATE_VALUE), ret(builtinCall("clamp", T, ref(SATURATE_VALUE), number(0), number(1))));
    private static final Local SHADE_THIS = local(0, "this", LIGHT);
    static final Function SHADE = function("lib", "Light.shade", VEC3, List.of(SHADE_THIS), ret(binary(BinaryOperator.MULTIPLY, field(ref(SHADE_THIS), "color", VEC3), field(ref(SHADE_THIS), "intensity", FLOAT), VEC3)));
    private static final Local SPLIT_VALUE = parameter(0, "value", VEC4, Qualifier.IN);
    private static final Local SPLIT_RGB = parameter(1, "rgb", VEC3, Qualifier.OUT);
    private static final Local SPLIT_ALPHA = parameter(2, "alpha", FLOAT, Qualifier.INOUT);
    static final Function SPLIT = function("lib", "split", AvelShaderType.VOID, List.of(SPLIT_VALUE, SPLIT_RGB, SPLIT_ALPHA), evaluate(assign(ref(SPLIT_RGB), swizzle(ref(SPLIT_VALUE), "rgb", VEC3))), evaluate(compound(BinaryOperator.MULTIPLY, ref(SPLIT_ALPHA), swizzle(ref(SPLIT_VALUE), "a", FLOAT))));
    private static final Local SURFACE_VALUE = local(0, "surface", SURFACE);
    static final Function SURFACE_UV = function("lib", "surfaceUv", VEC2, List.of(SURFACE_VALUE), ret(index(field(ref(SURFACE_VALUE), "uvs", new Array(VEC2, 2)), integer(1), VEC2)));

    private static AvelShaderModule library() {
        Interface shaded = new Interface(new SymbolId("lib", "Shaded"), List.of(new Requirement("shade", List.of(), VEC3)), AT);
        return module("lib").structs(LIGHT, SURFACE).interfaces(shaded).constants(WEIGHTS).functions(SATURATE, SHADE, SPLIT, SURFACE_UV).build();
    }

    static final Resource FRAME_TIME = resource("host", "frameTime", ResourceKind.UNIFORM, FLOAT, "");
    static final Resource NOISE = resource("host", "noise", ResourceKind.TEXTURE, SAMPLER_2D, "");

    private static AvelShaderModule host() {
        return module("host").resources(FRAME_TIME, NOISE).build();
    }

    static final Option EXPOSURE = option("pack", "EXPOSURE", number(1), true);
    static final Option QUALITY = option("pack", "QUALITY", integer(2), false, integer(1), integer(2), integer(3));
    static final Option MENU_SCALE = option("pack", "MENU_SCALE", number(1), false);
    static final Resource ALBEDO = resource("pack", "albedo", ResourceKind.TEXTURE, SAMPLER_2D, "");
    static final Resource SHADOW_MAP = resource("pack", "shadowMap", ResourceKind.TEXTURE, Opaque.of(Kind.SAMPLER, Scalar.FLOAT, Dimension.D2, false, true), "");
    static final Resource LAYERS = resource("pack", "layers", ResourceKind.TEXTURE, Opaque.of(Kind.SAMPLER, Scalar.FLOAT, Dimension.D2, true, false), "");
    static final Resource SCENE = resource("pack", "scene", ResourceKind.TARGET, SAMPLER_2D, "rgba16f");
    static final Resource RESULT = resource("pack", "result", ResourceKind.TARGET, SAMPLER_2D, "rgba16f");
    static final Resource BLOOM = resource("pack", "bloom", ResourceKind.TARGET, SAMPLER_2D, "rgba16f");
    static final Struct CAMERA_BLOCK = new Struct("pack", "CameraData", List.of(member("viewProjection", MAT4), member("eye", VEC3), member("near", FLOAT)), List.of());
    static final Resource CAMERA = resource("pack", "Camera", ResourceKind.UNIFORM_BLOCK, CAMERA_BLOCK, "");
    static final Struct PARTICLE_BLOCK = new Struct("pack", "ParticleData", List.of(member("count", UINT), member("positions", new Array(VEC4, 0))), List.of());
    static final Resource PARTICLES_BUFFER = resource("pack", "Particles", ResourceKind.STORAGE_BUFFER, PARTICLE_BLOCK, "");
    static final Resource HISTORY = resource("pack", "history", ResourceKind.IMAGE, IMAGE_2D, "RGBA16F");

    private static AvelShaderModule pack() {
        return module("pack").options(EXPOSURE, QUALITY, SHADOW_SOFTNESS, MENU_SCALE).resources(ALBEDO, SHADOW_MAP, LAYERS, SCENE, RESULT, BLOOM, CAMERA, PARTICLES_BUFFER, HISTORY).entries(sceneVertex(), sceneFragment(), grade(), gather(), particles(), tessControl(), tessEvaluation(), outline(), core(), layer()).build();
    }

    private static Entry sceneVertex() {
        Local uv = local(0, "uv", VEC2);
        Local normal = local(1, "normal", VEC3);
        Local material = local(2, "material", INT);
        Local depthHint = local(3, "depthHint", FLOAT);
        Expression position = builtin("position", VEC4);
        Function main = main("pack", declare(uv, builtin("vertex.uv0", VEC2)), declare(normal, builtinCall("normalize", VEC3, builtin("vertex.normal", VEC3))), declare(material, binary(BinaryOperator.MODULO, builtin("vertex.id", INT), integer(4), INT)), declare(depthHint, new Convert(FLOAT, builtin("vertex.instance", INT), AT)), evaluate(assign(position, binary(BinaryOperator.MULTIPLY, field(global(CAMERA.id(), CAMERA_BLOCK), "viewProjection", MAT4), builtin("vertex.position", VEC4), VEC4))), branch(binary(BinaryOperator.GREATER, global(EXPOSURE.id(), FLOAT), number(2), BOOL), evaluate(compound(BinaryOperator.ADD, swizzle(position, "y", FLOAT), number(0.001))), null));
        return entry(SCENE_VERTEX, Stage.VERTEX, List.of(), List.of(interpolant(uv), interpolant(normal), new Interpolant(material, Interpolation.FLAT, false), new Interpolant(depthHint, Interpolation.NO_PERSPECTIVE, false)), List.of(), main);
    }

    private static Entry sceneFragment() {
        Local material = local(0, "material", INT);
        Local uv = local(1, "uv", VEC2);
        Local base = local(2, "base", VEC4);
        Local light = local(3, "light", LIGHT);
        Local lit = local(4, "lit", VEC3);
        Local clamped = local(5, "clamped", VEC3);
        Local grey = local(6, "grey", FLOAT);
        Local rgb = local(7, "rgb", VEC3);
        Local alpha = local(8, "alpha", FLOAT);
        Local sum = local(9, "sum", FLOAT);
        Local i = local(10, "i", INT);
        Local j = local(11, "j", INT);
        Local k = local(12, "k", INT);
        Local steps = local(13, "steps", INT);
        Local mask = local(14, "mask", UINT);
        Local smallest = local(15, "smallest", INT);
        Local shadow = local(16, "shadow", FLOAT);
        Local layered = local(17, "layered", VEC4);
        Local count = local(18, "count", INT);
        Local spread = local(19, "spread", VEC3);
        Local pick = local(20, "pick", FLOAT);
        Local surface = local(21, "surface", SURFACE);
        Local input = local(22, "input", FLOAT);
        Expression sumRef = ref(sum);
        Call shade = new Call(new SymbolId("lib", "Shaded.shade()"), List.of(LIGHT), List.of(ref(light)), VEC3, AT);
        Call saturateVector = new Call(SATURATE.id(), List.of(VEC3), List.of(ref(lit)), VEC3, AT);
        Call saturateScalar = new Call(SATURATE.id(), List.of(FLOAT), List.of(swizzle(ref(base), "r", FLOAT)), FLOAT, AT);
        For weighted = new For(List.of(declare(i, integer(0))), binary(BinaryOperator.LESS, ref(i), integer(3), BOOL), unary(UnaryOperator.POST_INCREMENT, ref(i)), block(evaluate(compound(BinaryOperator.ADD, sumRef, index(global(WEIGHTS.id(), new Array(FLOAT, 3)), ref(i), FLOAT)))), FOR_LOCATION);
        For paired = new For(List.of(declare(j, integer(0)), declare(k, integer(2))), binary(BinaryOperator.LESS, ref(j), ref(k), BOOL), unary(UnaryOperator.PRE_INCREMENT, ref(j)), evaluate(compound(BinaryOperator.SUBTRACT, sumRef, number(0.01))), AT);
        While bounded = new While(binary(BinaryOperator.LESS, ref(steps), global(QUALITY.id(), INT), BOOL), block(evaluate(unary(UnaryOperator.POST_INCREMENT, ref(steps))), branch(binary(BinaryOperator.EQUAL, ref(steps), integer(2), BOOL), new Break(AT), new Continue(AT))), AT);
        DoWhile drain = new DoWhile(block(evaluate(unary(UnaryOperator.PRE_DECREMENT, ref(steps)))), binary(BinaryOperator.GREATER, ref(steps), integer(0), BOOL), AT);
        Switch byMaterial = new Switch(ref(material), List.of(new Case(List.of(integer(0), integer(1)), false, List.of(evaluate(compound(BinaryOperator.MULTIPLY, sumRef, number(2))), new Break(AT))), new Case(List.of(), true, List.of(evaluate(compound(BinaryOperator.ADD, sumRef, number(1)))))), AT);
        Expression bloomValue = binary(BinaryOperator.MULTIPLY, binary(BinaryOperator.SUBTRACT, sumRef, binary(BinaryOperator.SUBTRACT, number(1), ref(shadow), FLOAT), FLOAT), unary(UnaryOperator.NEGATE, unary(UnaryOperator.NEGATE, global(EXPOSURE.id(), FLOAT))), FLOAT);
        List<Statement> body = new ArrayList<>();
        body.add(declare(base, builtinCall("texture", VEC4, global(ALBEDO.id(), SAMPLER_2D), ref(uv))));
        body.add(branch(binary(BinaryOperator.LESS, swizzle(ref(base), "a", FLOAT), number(0.1), BOOL), new Discard(DISCARD_LOCATION), null));
        body.add(declare(light, construct(LIGHT, construct(VEC3, number(1)), number(2))));
        body.add(declare(lit, shade));
        body.add(declare(clamped, saturateVector));
        body.add(declare(grey, saturateScalar));
        body.add(declare(rgb, null));
        body.add(declare(alpha, number(1)));
        body.add(evaluate(call(SPLIT, ref(base), ref(rgb), ref(alpha))));
        body.add(declare(sum, field(global(CAMERA.id(), CAMERA_BLOCK), "near", FLOAT)));
        body.add(weighted);
        body.add(paired);
        body.add(declare(steps, integer(0)));
        body.add(bounded);
        body.add(drain);
        body.add(byMaterial);
        body.add(declare(mask, binary(BinaryOperator.BIT_AND, unsigned(255), new Convert(UINT, ref(material), AT), UINT)));
        body.add(declare(smallest, new Literal(INT, Integer.MIN_VALUE, AT)));
        body.add(declare(shadow, builtinCall("texture", FLOAT, global(SHADOW_MAP.id(), SHADOW_MAP.type()), construct(VEC3, ref(uv), number(0.5)))));
        body.add(declare(layered, builtinCall("texture", VEC4, global(LAYERS.id(), LAYERS.type()), construct(VEC3, ref(uv), number(1)))));
        body.add(declare(count, builtinCall("length", INT, global(WEIGHTS.id(), new Array(FLOAT, 3)))));
        body.add(declare(spread, swizzle(ref(grey), "xxx", VEC3)));
        body.add(declare(pick, conditional(builtin("fragment.alphaTested", BOOL), swizzle(ref(grey), "x", FLOAT), number(0))));
        body.add(declare(surface, construct(SURFACE, ref(light), construct(new Array(VEC2, 2), ref(uv), ref(uv)))));
        body.add(declare(input, swizzle(call(SURFACE_UV, ref(surface)), "x", FLOAT)));
        body.add(evaluate(compound(BinaryOperator.ADD, sumRef, binary(BinaryOperator.MULTIPLY, swizzle(builtinCall("texture", VEC4, global(NOISE.id(), SAMPLER_2D), ref(uv)), "r", FLOAT), global(FRAME_TIME.id(), FLOAT), FLOAT))));
        body.add(evaluate(assign(global(RESULT.id(), VEC4), construct(VEC4, binary(BinaryOperator.ADD, binary(BinaryOperator.MULTIPLY, ref(clamped), ref(rgb), VEC3), ref(spread), VEC3), ref(alpha))), RESULT_LINE));
        body.add(evaluate(assign(global(BLOOM.id(), VEC4), construct(VEC4, binary(BinaryOperator.ADD, bloomValue, binary(BinaryOperator.ADD, ref(pick), ref(input), FLOAT), FLOAT), new Convert(FLOAT, ref(mask), AT), new Convert(FLOAT, binary(BinaryOperator.ADD, ref(smallest), ref(count), INT), AT), swizzle(ref(layered), "a", FLOAT)))));
        body.add(evaluate(assign(builtin("fragment.depth", FLOAT), swizzle(builtin("fragment.coord", VEC4), "z", FLOAT))));
        Function main = main("pack", body);
        return entry(SCENE_FRAGMENT, Stage.FRAGMENT, List.of(new Interpolant(material, Interpolation.FLAT, false), interpolant(uv)), List.of(), List.of(new Output(RESULT.id(), VEC4, 0), new Output(BLOOM.id(), VEC4, 1)), main);
    }

    private static Entry grade() {
        Expression uv = builtin("screen.uv", VEC2);
        Expression scene = builtinCall("texture", VEC4, global(SCENE.id(), SAMPLER_2D), uv);
        Function main = main("pack", evaluate(assign(builtin("screen.color", VEC4), binary(BinaryOperator.MULTIPLY, scene, global(SHADOW_SOFTNESS.id(), FLOAT), VEC4))));
        return entry(GRADE, Stage.FRAGMENT, List.of(), List.of(), List.of(), main);
    }

    private static Entry gather() {
        Expression gathered = builtinCall("textureGather", VEC4, global(ALBEDO.id(), SAMPLER_2D), builtin("screen.uv", VEC2));
        Expression highest = new Convert(FLOAT, builtinCall("findMSB", INT, integer(40)), AT);
        Function main = main("pack", evaluate(assign(builtin("screen.color", VEC4), binary(BinaryOperator.MULTIPLY, gathered, highest, VEC4))));
        return entry(GATHER, Stage.FRAGMENT, List.of(), List.of(), List.of(), main);
    }

    private static Entry particles() {
        Local id = local(0, "id", UINT);
        Expression positions = field(global(PARTICLES_BUFFER.id(), PARTICLE_BLOCK), "positions", new Array(VEC4, 0));
        List<Statement> body = new ArrayList<>();
        body.add(declare(id, swizzle(builtin("compute.id", Numeric.vector(Scalar.UINT, 3)), "x", UINT)));
        body.add(branch(binary(BinaryOperator.GREATER_EQUAL, ref(id), new Convert(UINT, builtinCall("length", INT, positions), AT), BOOL), ret(null), null));
        body.add(evaluate(compound(BinaryOperator.ADD, index(positions, ref(id), VEC4), construct(VEC4, number(0.1)))));
        body.add(evaluate(builtinCall("atomicAdd", UINT, field(global(PARTICLES_BUFFER.id(), PARTICLE_BLOCK), "count", UINT), unsigned(1))));
        body.add(evaluate(builtinCall("imageStore", AvelShaderType.VOID, global(HISTORY.id(), IMAGE_2D), new Convert(IVEC2, swizzle(builtin("compute.id", Numeric.vector(Scalar.UINT, 3)), "xy", Numeric.vector(Scalar.UINT, 2)), AT), index(positions, ref(id), VEC4))));
        body.add(evaluate(builtinCall("barrier", AvelShaderType.VOID)));
        Function main = main("pack", body);
        return entry(PARTICLES, Stage.COMPUTE, List.of(), List.of(), List.of(), main);
    }

    private static Entry tessControl() {
        Local controlPoint = local(0, "controlPoint", new Array(VEC3, 0));
        Local patchPoint = local(1, "patchPoint", new Array(VEC3, 0));
        Local level = local(2, "level", FLOAT);
        Expression invocation = builtin("tess.invocation", INT);
        List<Statement> body = new ArrayList<>();
        body.add(declare(patchPoint, null));
        body.add(evaluate(assign(index(ref(patchPoint), invocation, VEC3), index(ref(controlPoint), invocation, VEC3))));
        body.add(evaluate(assign(index(builtin("position", new Array(VEC4, 0)), invocation, VEC4), index(builtin("position.in", new Array(VEC4, 0)), invocation, VEC4))));
        body.add(evaluate(assign(index(builtin("tess.outer", new Array(FLOAT, 4)), integer(0), FLOAT), number(4))));
        body.add(evaluate(assign(index(builtin("tess.outer", new Array(FLOAT, 4)), integer(1), FLOAT), number(4))));
        body.add(evaluate(assign(index(builtin("tess.outer", new Array(FLOAT, 4)), integer(2), FLOAT), number(4))));
        body.add(evaluate(assign(index(builtin("tess.inner", new Array(FLOAT, 2)), integer(0), FLOAT), number(4))));
        body.add(declare(level, new Convert(FLOAT, builtin("tess.vertices", INT), AT)));
        body.add(evaluate(builtinCall("barrier", AvelShaderType.VOID)));
        Function main = main("pack", body);
        return new Entry(TESS_CONTROL, Stage.TESS_CONTROL, List.of(interpolant(controlPoint)), List.of(interpolant(patchPoint), new Interpolant(level, Interpolation.SMOOTH, true)), List.of(), new int[0], main, List.of("3"));
    }

    private static Entry tessEvaluation() {
        Local patchPoint = local(0, "patchPoint", new Array(VEC3, 0));
        Local level = local(1, "level", FLOAT);
        Expression coord = builtin("tess.coord", VEC3);
        Expression blended = binary(BinaryOperator.ADD, binary(BinaryOperator.ADD, binary(BinaryOperator.MULTIPLY, index(ref(patchPoint), integer(0), VEC3), swizzle(coord, "x", FLOAT), VEC3), binary(BinaryOperator.MULTIPLY, index(ref(patchPoint), integer(1), VEC3), swizzle(coord, "y", FLOAT), VEC3), VEC3), binary(BinaryOperator.MULTIPLY, index(ref(patchPoint), integer(2), VEC3), swizzle(coord, "z", FLOAT), VEC3), VEC3);
        Function main = main("pack", evaluate(assign(builtin("position", VEC4), construct(VEC4, blended, ref(level)))));
        return new Entry(TESS_EVALUATION, Stage.TESS_EVALUATION, List.of(interpolant(patchPoint), new Interpolant(level, Interpolation.SMOOTH, true)), List.of(), List.of(), new int[0], main, List.of("triangles", "equal_spacing", "ccw"));
    }

    private static Entry outline() {
        Local uv = local(0, "uv", new Array(VEC2, 0));
        Local edgeUv = local(1, "edgeUv", VEC2);
        Local corner = local(2, "corner", INT);
        For corners = new For(List.of(declare(corner, integer(0))), binary(BinaryOperator.LESS, ref(corner), integer(3), BOOL), unary(UnaryOperator.POST_INCREMENT, ref(corner)), block(evaluate(assign(builtin("position", VEC4), index(builtin("position.in", new Array(VEC4, 0)), ref(corner), VEC4))), evaluate(assign(ref(edgeUv), index(ref(uv), ref(corner), VEC2))), evaluate(builtinCall("EmitVertex", AvelShaderType.VOID))), AT);
        Function main = main("pack", declare(edgeUv, null), corners, evaluate(builtinCall("EndPrimitive", AvelShaderType.VOID)));
        return new Entry(OUTLINE, Stage.GEOMETRY, List.of(interpolant(uv)), List.of(interpolant(edgeUv)), List.of(), new int[0], main, List.of("triangles", "line_strip", "4"));
    }

    private static Entry core() {
        Expression coord = swizzle(builtin("fragment.coord", VEC4), "xy", VEC2);
        Function main = main("pack", evaluate(assign(builtin("color", VEC4), construct(VEC4, coord, number(0), number(1)))), branch(builtin("fragment.front", BOOL), evaluate(assign(builtin("emission", FLOAT), number(1))), null));
        return entry(CORE, Stage.FRAGMENT, List.of(), List.of(), List.of(), main);
    }

    private static Entry layer() {
        Expression pulse = builtinCall("sin", FLOAT, builtin("menu.time", FLOAT));
        Expression scaled = binary(BinaryOperator.MULTIPLY, builtin("screen.uv", VEC2), binary(BinaryOperator.MULTIPLY, global(MENU_SCALE.id(), FLOAT), builtin("hover.MENU_SCALE", FLOAT), FLOAT), VEC2);
        Expression aspect = binary(BinaryOperator.DIVIDE, swizzle(builtin("menu.resolution", VEC2), "x", FLOAT), swizzle(builtin("menu.resolution", VEC2), "y", FLOAT), FLOAT);
        Function main = main("pack", evaluate(assign(builtin("screen.color", VEC4), construct(VEC4, scaled, pulse, aspect))));
        return entry(LAYER, Stage.FRAGMENT, List.of(), List.of(), List.of(), main);
    }
}

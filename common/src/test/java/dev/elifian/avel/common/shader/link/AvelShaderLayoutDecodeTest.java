package dev.elifian.avel.common.shader.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Block;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinCall;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Call;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Conditional;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Declare;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Discard;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.If;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Index;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Return;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Swizzle;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The host layout decodes: each layout's vertex shader compiles with its raw attributes at the layout's locations, and one
 * packed vertex decodes to the values its encoder packed, by the formulas of the layout's GLSL prelude.
 */
final class AvelShaderLayoutDecodeTest {
    private static final String SCENE = """
            target sceneTex : RGBA8 output;
            pass terrain draws(terrain_solid) {
                vertex {
                    out vec4 color = vertex.color;
                    out vec4 uvs = vec4(vertex.uv0, vertex.uv2);
                    out vec3 normal = vertex.normal;
                    out vec4 tangent = vertex.tangent;
                    flat out ivec2 entity = vertex.entity;
                    out vec4 mid = vec4(vertex.midTex, vertex.midBlock.xy);
                    flat out int material = vertex.dhMaterial;
                    position = projectionMatrix * modelViewMatrix * vertex.position;
                }
                fragment {
                    sceneTex = color * uvs + vec4(normal, float(entity.x + material)) + tangent + mid;
                }
            }
            """;
    /** Attribute lists as AvelVertexLayouts builds them; repeated here because that class needs Minecraft. */
    private static final List<String> SODIUM_EXTENDED = List.of("avel_Entity", "avel_MidTexCoord", "avel_Tangent", "avel_Normal", "avel_MidBlock");
    private static final List<String> SODIUM_08 = concat(List.of("a_Position", "a_Color", "a_TexCoord", "a_LightAndData"), SODIUM_EXTENDED);
    private static final List<String> SODIUM_05 = concat(List.of("", "a_PosId", "a_Color", "a_TexCoord", "a_LightCoord"), SODIUM_EXTENDED);
    private static final List<String> EMBEDDIUM_03 = concat(List.of("a_PosId", "a_Color", "a_TexCoord", "a_LightCoord"), SODIUM_EXTENDED);
    private static final List<String> VANILLA_BLOCK = List.of("Position", "Color", "UV0", "UV2", "Normal", "avel_Entity", "avel_MidTexCoord", "avel_Tangent", "avel_MidBlock");
    private static final List<String> VANILLA_CHUNK = List.of("Position", "Color", "UV0", "UV2", "Normal", "ChunkPosition");
    private static final List<String> DISTANT_HORIZONS = List.of("avel_dhPosition", "avel_dhColor", "avel_dhData");
    private static final double[] MATERIAL_BLOCKS = {0.0, 10.0, 20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0, 100.0, 110.0, 120.0, 130.0, 140.0, 150.0};

    @TempDir
    Path directory;

    private static List<String> concat(List<String> first, List<String> second) {
        List<String> joined = new ArrayList<>(first);
        joined.addAll(second);
        return List.copyOf(joined);
    }

    private static String resource(String path) {
        try (InputStream stream = AvelShaderLayoutDecodeTest.class.getClassLoader().getResourceAsStream("assets/avel/shaders/" + path.substring("@avel/".length()))) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static AvelShaderVertexFormat format(String root, List<String> attributes) {
        return format(root, attributes, AvelShaderHostCode.NONE);
    }

    private static AvelShaderVertexFormat format(String root, List<String> attributes, AvelShaderHostCode host) {
        return new AvelShaderVertexFormat(AvelShaderVertexFormat.decodes(root, AvelShaderLayoutDecodeTest::resource), attributes, host);
    }

    private static AvelShaderVertexFormat sodium09() {
        return format("@avel/layout/sodium_0.9.avsl", SODIUM_08, AvelShaderHostCode.everywhere(resource("@avel/layout/sodium_0.9_base_instance.glsl")));
    }

    private static List<AvelLinkedShader> link(AvelShaderVertexFormat format) {
        String prelude = AvelHostPrelude.generate(false, List.of(), Map.of(), List.of());
        AvelShaderSession.Result result = new AvelShaderSession(Map.of("main.avsl", SCENE, AvelHostPrelude.PATH, prelude)::get, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null))).check("main.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        AvelShaderModule main = result.modules().get("main.avsl");
        return AvelShaderLinker.link(List.copyOf(result.modules().values()), main.passes().get(0).entries(), AvelShaderSpecialization.DEFAULTS.withVertexFormat(format));
    }

    private static List<String> attributes(AvelLinkedShader vertex) {
        return vertex.vertexInputs().stream().map(attribute -> attribute.name() + " " + attribute.type() + "@" + attribute.location()).toList();
    }

    @Test
    void everyLayoutBindsItsRawAttributesAndCompiles() throws IOException, InterruptedException {
        Map<String, AvelShaderVertexFormat> formats = Map.of(
                "vanilla block", format("@avel/layout/vanilla.avsl", VANILLA_BLOCK),
                "vanilla chunk", format("@avel/layout/vanilla.avsl", VANILLA_CHUNK),
                "sodium 0.8", format("@avel/layout/sodium_0.8.avsl", SODIUM_08),
                "sodium 0.5", format("@avel/layout/sodium_0.5.avsl", SODIUM_05),
                "embeddium 0.3", format("@avel/layout/sodium_0.5.avsl", EMBEDDIUM_03),
                "distant horizons", format("@avel/compat/distant_horizons/vertex.avsl", DISTANT_HORIZONS),
                "sodium 0.9", sodium09());
        Map<String, List<String>> expected = Map.of(
                "vanilla block", List.of("Position vec3@0", "Color vec4@1", "UV0 vec2@2", "UV2 ivec2@3", "Normal vec3@4", "avel_Entity ivec2@5", "avel_MidTexCoord vec2@6", "avel_Tangent vec4@7", "avel_MidBlock vec4@8"),
                "vanilla chunk", List.of("Position vec3@0", "Color vec4@1", "UV0 vec2@2", "UV2 ivec2@3", "Normal vec3@4", "ChunkPosition ivec3@5"),
                "sodium 0.8", List.of("a_Position uvec2@0", "a_Color vec4@1", "a_TexCoord uvec2@2", "a_LightAndData uvec4@3", "avel_Entity uint@4", "avel_MidTexCoord vec2@5", "avel_Tangent vec4@6", "avel_Normal vec4@7", "avel_MidBlock vec4@8"),
                "sodium 0.5", List.of("a_PosId uvec4@1", "a_Color vec4@2", "a_TexCoord vec2@3", "a_LightCoord ivec2@4", "avel_Entity uint@5", "avel_MidTexCoord vec2@6", "avel_Tangent vec4@7", "avel_Normal vec4@8", "avel_MidBlock vec4@9"),
                "embeddium 0.3", List.of("a_PosId uvec4@0", "a_Color vec4@1", "a_TexCoord vec2@2", "a_LightCoord ivec2@3", "avel_Entity uint@4", "avel_MidTexCoord vec2@5", "avel_Tangent vec4@6", "avel_Normal vec4@7", "avel_MidBlock vec4@8"),
                "distant horizons", List.of("avel_dhPosition uvec4@0", "avel_dhColor vec4@1", "avel_dhData uvec4@2"),
                "sodium 0.9", List.of("a_Position uvec2@0", "a_Color vec4@1", "a_TexCoord uvec2@2", "a_LightAndData uvec4@3", "avel_Entity uint@4", "avel_MidTexCoord vec2@5", "avel_Tangent vec4@6", "avel_Normal vec4@7", "avel_MidBlock vec4@8"));
        for (Map.Entry<String, AvelShaderVertexFormat> layout : formats.entrySet()) {
            List<AvelLinkedShader> program = link(layout.getValue());
            assertEquals(expected.get(layout.getKey()), attributes(program.get(0)), layout.getKey());
            for (AvelShaderTarget target : AvelShaderTarget.values()) {
                // glslang declares gl_BaseInstanceARB from GLSL 450 only; drivers expose the extension from GLSL 140.
                if (layout.getKey().equals("sodium 0.9") && target.version < 450) continue;
                this.compile(layout.getKey() + " " + target, target, AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS));
            }
        }
    }

    @Test
    void aFragmentGuardRunsBeforeThePackEntryAndCompiles() throws IOException, InterruptedException {
        Map<String, List<String>> textures = Map.of("hide_behind_near_terrain", List.of("avel_mainDepth0", "avel_vanillaColumns"), "fade_into_far_geometry", List.of());
        AvelShaderVertexFormat plain = format("@avel/compat/distant_horizons/vertex.avsl", DISTANT_HORIZONS);
        for (Map.Entry<String, List<String>> guard : textures.entrySet()) {
            List<AvelLinkedShader> program = link(plain.withFragmentGuard(AvelShaderVertexFormat.decodes("@avel/layout/" + guard.getKey() + ".avsl", AvelShaderLayoutDecodeTest::resource)));
            Statement vertexStart = program.get(0).entry().main().body().statements().get(0);
            assertTrue(vertexStart instanceof Declare declare && declare.initializer() instanceof Swizzle offset && offset.components().equals("xyz") && offset.base() instanceof Call, vertexStart::toString);
            AvelLinkedShader fragment = program.get(1);
            assertTrue(fragment.entry().main().body().statements().get(0) instanceof If test && test.condition() instanceof Call && test.then() instanceof Discard, guard.getKey());
            assertNotEquals(link(plain).get(1).variantKey(), fragment.variantKey());
            for (AvelShaderTarget target : AvelShaderTarget.values()) {
                List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS);
                assertEquals(guard.getValue(), emitted.get(1).reflection().resources().stream().filter(resource -> resource.kind() == ResourceKind.TEXTURE).map(resource -> resource.id().name()).sorted().toList());
                this.compile(guard.getKey() + " " + target, target, emitted);
            }
        }
    }

    @Test
    void decodesAreChosenByTheAttributesTheLayoutBinds() {
        AvelShaderVertexFormat block = format("@avel/layout/vanilla.avsl", VANILLA_BLOCK);
        AvelShaderVertexFormat chunk = format("@avel/layout/vanilla.avsl", VANILLA_CHUNK);
        assertEquals("vertexPosition(vec3)", block.decode(AvelShaderVertexInput.POSITION).function().id().name());
        assertEquals("vertexPosition(vec3,ivec3)", chunk.decode(AvelShaderVertexInput.POSITION).function().id().name());
        assertEquals(AvelShaderVertexFormat.VANILLA_PATH, block.decode(AvelShaderVertexInput.UV2).module().name());
        assertNull(chunk.decode(AvelShaderVertexInput.TANGENT));
        assertNull(format("@avel/layout/sodium_0.8.avsl", SODIUM_08).decode(AvelShaderVertexInput.DH_MATERIAL));
    }

    @Test
    void aPackedSodium08VertexDecodesToWhatTheMesherPacked() {
        Evaluator decode = new Evaluator(link(format("@avel/layout/sodium_0.8.avsl", SODIUM_08)).get(0), Map.of("avel_sodium_regionOffset", new double[]{100.0, -64.0, 200.0}, "avel_sodium_texCoordShrink", new double[]{1.0 / 4096.0, 1.0 / 8192.0}));
        long[] encoded = {(long) ((3.25 + 8.0) * 32768.0), (long) ((7.5 + 8.0) * 32768.0), (long) ((-2.0 + 8.0) * 32768.0)};
        double[] position = {(encoded[0] >> 10) | (encoded[1] >> 10) << 10 | (encoded[2] >> 10) << 20, (encoded[0] & 1023) | (encoded[1] & 1023) << 10 | (encoded[2] & 1023) << 20};
        double section = 5 << 5 | 2 | 3 << 2;
        double[] lightAndData = {240.0, 64.0, 1.0, section};
        assertClose(new double[]{3.25 + 100.0 + 80.0, 7.5 - 64.0 + 32.0, -2.0 + 200.0 + 48.0, 1.0}, decode.call("vertexPosition", position, lightAndData));
        assertClose(new double[]{0.25 + 1.0 / 4096.0, 0.75 - 1.0 / 8192.0}, decode.call("vertexUv0", new double[]{8192 | 32768, 24576}));
        assertClose(new double[]{248.0 / 256.0, 72.0 / 256.0}, decode.call("vertexUv2", lightAndData));
        assertClose(new double[]{7.0, 1.0}, decode.call("vertexEntity", new double[]{(7 + 1) << 1 | 1}));
        assertClose(new double[]{-1.0, -1.0}, decode.call("vertexEntity", new double[]{0.0}));
        assertClose(new double[]{0.0, 0.0, 1.0}, decode.call("vertexNormal", new double[]{0.0, 0.0, 0.5, 0.0}));
    }

    @Test
    void aSodium09VertexReadsTheRegionOffsetOfItsBaseInstanceWithoutLightBias() {
        double[] offsets = new double[256 * 4];
        offsets[3 * 4] = 100.0;
        offsets[3 * 4 + 1] = -64.0;
        offsets[3 * 4 + 2] = 200.0;
        Evaluator decode = new Evaluator(link(sodium09()).get(0), Map.of("avel_sodium_regionOffsets", offsets, "avel_baseInstance", new double[]{3.0}, "avel_sodium_texCoordShrink", new double[]{0.0, 0.0}));
        long[] encoded = {(long) ((3.25 + 8.0) * 32768.0), (long) ((7.5 + 8.0) * 32768.0), (long) ((-2.0 + 8.0) * 32768.0)};
        double[] position = {(encoded[0] >> 10) | (encoded[1] >> 10) << 10 | (encoded[2] >> 10) << 20, (encoded[0] & 1023) | (encoded[1] & 1023) << 10 | (encoded[2] & 1023) << 20};
        double[] lightAndData = {240.0, 64.0, 1.0, 0.0};
        assertClose(new double[]{3.25 + 100.0, 7.5 - 64.0, -2.0 + 200.0, 1.0}, decode.call("vertexPosition", position, lightAndData));
        assertClose(new double[]{240.0 / 256.0, 64.0 / 256.0}, decode.call("vertexUv2", lightAndData));
    }

    @Test
    void onlyHostModulesDeclareExterns() {
        String pack = """
                extern uniform float hostValue[4];
                extern float hostFunction();
                """;
        AvelShaderSession.Result result = new AvelShaderSession(Map.of("pack.avsl", pack)::get, List.of()).check("pack.avsl");
        assertEquals(2, result.problems().size(), result.problems()::toString);
        assertTrue(result.problems().stream().allMatch(problem -> problem.message().contains("extern declarations belong to Avel")), result.problems()::toString);
    }

    @Test
    void anExternTheHostCodeDoesNotDefineFailsTheLink() {
        AvelShaderVertexFormat format = format("@avel/layout/sodium_0.9.avsl", SODIUM_08, AvelShaderHostCode.everywhere("uint otherFunction() { return 0u; }"));
        AvelShaderLinkException failure = assertThrows(AvelShaderLinkException.class, () -> link(format));
        assertTrue(failure.getMessage().contains("avel_baseInstance"), failure::getMessage);
    }

    @Test
    void aPackedSodium05VertexDecodesToWhatTheMesherPacked() {
        Evaluator decode = new Evaluator(link(format("@avel/layout/sodium_0.5.avsl", SODIUM_05)).get(0), Map.of("avel_sodium_regionOffset", new double[]{100.0, -64.0, 200.0}));
        double drawId = 5 << 5 | 2 | 3 << 2;
        double[] posId = {(3.25 + 8.0) * 2048.0, (7.5 + 8.0) * 2048.0, (-2.0 + 8.0) * 2048.0, (long) drawId << 8 | 1};
        assertClose(new double[]{3.25 + 100.0 + 80.0, 7.5 - 64.0 + 32.0, -2.0 + 200.0 + 48.0, 1.0}, decode.call("vertexPosition", posId));
        assertClose(new double[]{0.25, 0.75}, decode.call("vertexUv0", new double[]{8192.0, 24576.0}));
        assertClose(new double[]{248.0 / 256.0, 72.0 / 256.0}, decode.call("vertexUv2", new double[]{240.0, 64.0}));
    }

    @Test
    void aPackedLodVertexDecodesToWhatDistantHorizonsPacked() {
        Evaluator decode = new Evaluator(link(format("@avel/compat/distant_horizons/vertex.avsl", DISTANT_HORIZONS)).get(0), Map.of("avel_dhModelOffset", new double[]{-5.0, 0.0, 3.0}, "avel_dhMaterialBlocks", MATERIAL_BLOCKS));
        double micro = 1 | 16 | 32;
        double lights = 13 * 16 + 5;
        double[] position = {10.0, 70.0, 20.0, (long) micro << 8 | (long) lights};
        double[] westFace = {9.0, 4.0, 0.0, 0.0};
        assertClose(new double[]{10.0 + 0.01 - 5.0, 70.0, 20.0 - 0.01 + 3.0, 1.0}, decode.call("vertexPosition", position));
        assertClose(new double[]{13.5 / 16.0, 5.5 / 16.0}, decode.call("vertexUv2", position));
        assertClose(new double[]{-1.0, 0.0, 0.0}, decode.call("vertexNormal", westFace));
        assertClose(new double[]{0.0, 0.0, 1.0, 1.0}, decode.call("vertexTangent", westFace));
        assertClose(new double[]{20.0 / 16.0, 70.0 / 16.0}, decode.call("vertexUv0", position, westFace));
        assertClose(new double[]{9.0}, decode.call("vertexDhMaterial", westFace));
        assertClose(new double[]{MATERIAL_BLOCKS[9], 0.0}, decode.call("vertexEntity", westFace));
        assertClose(new double[]{MATERIAL_BLOCKS[15], 0.0}, decode.call("vertexEntity", new double[]{40.0, 0.0, 0.0, 0.0}));
    }

    @Test
    void vanillaPositionsAddTheChunkOffsetOrTheChunkPositionRelativeToTheCamera() {
        Map<String, double[]> frame = Map.of("chunkOffset", new double[]{16.0, 0.0, -32.0}, "cameraPositionInt", new double[]{30.0, 60.0, -20.0}, "cameraPositionFract", new double[]{0.25, 0.5, 0.75}, "avelColorModulator", new double[]{1.0, 0.5, 0.5, 1.0});
        Evaluator block = new Evaluator(link(format("@avel/layout/vanilla.avsl", VANILLA_BLOCK)).get(0), frame);
        Evaluator chunk = new Evaluator(link(format("@avel/layout/vanilla.avsl", VANILLA_CHUNK)).get(0), frame);
        assertClose(new double[]{17.5, 2.0, -29.0, 1.0}, block.call("vertexPosition", new double[]{1.5, 2.0, 3.0}));
        assertClose(new double[]{1.5 + 2.0 - 0.25, 2.0 + 4.0 - 0.5, 3.0 + 4.0 - 0.75, 1.0}, chunk.call("vertexPosition", new double[]{1.5, 2.0, 3.0}, new double[]{32.0, 64.0, -16.0}));
        assertClose(new double[]{0.5, 0.25, 0.25, 1.0}, block.call("vertexColor", new double[]{0.5, 0.5, 0.5, 1.0}));
        assertClose(new double[]{248.0 / 256.0, 72.0 / 256.0}, block.call("vertexUv2", new double[]{240.0, 64.0}));
    }

    private static void assertClose(double[] expected, double[] actual) {
        assertArrayEquals(expected, actual, 1.0e-6, () -> Arrays.toString(actual));
    }

    /** Runs linked decode functions on the CPU, for the operations decodes use, with GLSL integer semantics. */
    private static final class Evaluator {
        private static final String COMPONENTS = "xyzwrgbastpq";
        private final Map<String, Function> functions = new HashMap<>();
        private final Map<SymbolId, Constant> constants = new HashMap<>();
        private final Map<String, double[]> uniforms;

        Evaluator(AvelLinkedShader shader, Map<String, double[]> uniforms) {
            for (Function function : shader.functions()) this.functions.put(function.id().toString(), function);
            for (Constant constant : shader.constants()) this.constants.put(constant.id(), constant);
            this.uniforms = uniforms;
        }

        double[] call(String name, double[]... arguments) {
            Function function = this.functions.values().stream().filter(candidate -> candidate.name().equals(name) && candidate.parameters().size() == arguments.length).findFirst().orElseThrow();
            return this.invoke(function, List.of(arguments));
        }

        /* An extern function returns the value given under its name, as the host code would. */
        private double[] invoke(Function function, List<double[]> arguments) {
            if (function.body() == null) return this.uniforms.get(function.name());
            Map<Integer, double[]> locals = new HashMap<>();
            for (int i = 0; i < arguments.size(); i++) locals.put(function.parameters().get(i).slot(), arguments.get(i));
            return this.run(function.body(), locals);
        }

        private double[] run(Statement statement, Map<Integer, double[]> locals) {
            if (statement instanceof Block block) {
                for (Statement inner : block.statements()) {
                    double[] returned = this.run(inner, locals);
                    if (returned != null) return returned;
                }
                return null;
            }
            if (statement instanceof Declare declare) {
                locals.put(declare.local().slot(), this.eval(declare.initializer(), locals));
                return null;
            }
            if (statement instanceof Return returned) return this.eval(returned.value(), locals);
            if (statement instanceof If branch) {
                if (this.eval(branch.condition(), locals)[0] != 0.0) return this.run(branch.then(), locals);
                return branch.otherwise() == null ? null : this.run(branch.otherwise(), locals);
            }
            throw new IllegalArgumentException("Unsupported statement " + statement);
        }

        private double[] eval(Expression expression, Map<Integer, double[]> locals) {
            if (expression instanceof Literal literal) return new double[]{literal.value()};
            if (expression instanceof LocalRef reference) return locals.get(reference.local().slot());
            if (expression instanceof GlobalRef reference) {
                Constant constant = this.constants.get(reference.id());
                if (constant != null) return this.eval(constant.value(), locals);
                double[] uniform = this.uniforms.get(reference.id().name());
                if (uniform == null) throw new IllegalArgumentException("No value for uniform " + reference.id());
                return uniform;
            }
            if (expression instanceof Unary unary) {
                double[] operand = this.eval(unary.operand(), locals);
                Scalar scalar = ((Numeric) unary.type()).scalar();
                double[] value = new double[operand.length];
                for (int i = 0; i < value.length; i++) {
                    value[i] = switch (unary.operator()) {
                        case NEGATE -> wrap(scalar, -operand[i]);
                        case NOT -> operand[i] == 0.0 ? 1.0 : 0.0;
                        case BIT_NOT -> wrap(scalar, ~(long) operand[i]);
                        default -> throw new IllegalArgumentException("Unsupported " + unary.operator());
                    };
                }
                return value;
            }
            if (expression instanceof Binary binary) {
                double[] left = this.eval(binary.left(), locals);
                double[] right = this.eval(binary.right(), locals);
                Scalar scalar = ((Numeric) binary.left().type()).scalar();
                double[] value = new double[Math.max(left.length, right.length)];
                for (int i = 0; i < value.length; i++) value[i] = apply(binary.operator(), scalar, left[left.length == 1 ? 0 : i], right[right.length == 1 ? 0 : i]);
                return value;
            }
            if (expression instanceof Conditional conditional) {
                return this.eval(this.eval(conditional.condition(), locals)[0] != 0.0 ? conditional.whenTrue() : conditional.whenFalse(), locals);
            }
            if (expression instanceof Call call) {
                List<double[]> arguments = new ArrayList<>();
                for (Expression argument : call.arguments()) arguments.add(this.eval(argument, locals));
                return this.invoke(this.functions.get(call.function().toString()), arguments);
            }
            if (expression instanceof BuiltinCall call) {
                List<double[]> arguments = new ArrayList<>();
                for (Expression argument : call.arguments()) arguments.add(this.eval(argument, locals));
                return builtin(call.name(), arguments);
            }
            if (expression instanceof Index index) {
                int size = ((Numeric) index.type()).componentCount();
                int element = (int) this.eval(index.index(), locals)[0];
                return Arrays.copyOfRange(this.eval(index.base(), locals), element * size, element * size + size);
            }
            if (expression instanceof Construct construct) return this.construct((Numeric) construct.type(), construct.arguments(), locals);
            if (expression instanceof Convert convert) return this.construct((Numeric) convert.type(), List.of(convert.value()), locals);
            if (expression instanceof Swizzle swizzle) {
                double[] base = this.eval(swizzle.base(), locals);
                double[] value = new double[swizzle.components().length()];
                for (int i = 0; i < value.length; i++) value[i] = base[COMPONENTS.indexOf(swizzle.components().charAt(i)) % 4];
                return value;
            }
            throw new IllegalArgumentException("Unsupported expression " + expression);
        }

        private double[] construct(Numeric type, List<Expression> arguments, Map<Integer, double[]> locals) {
            List<Double> components = new ArrayList<>();
            for (Expression argument : arguments) {
                for (double component : this.eval(argument, locals)) components.add(component);
            }
            double[] value = new double[type.componentCount()];
            for (int i = 0; i < value.length; i++) value[i] = convert(type.scalar(), components.get(components.size() == 1 ? 0 : i));
            return value;
        }

        private static double convert(Scalar scalar, double value) {
            return switch (scalar) {
                case BOOL -> value != 0.0 ? 1.0 : 0.0;
                case INT -> (int) (long) value;
                case UINT -> (long) value & 0xFFFFFFFFL;
                case FLOAT -> value;
            };
        }

        private static double wrap(Scalar scalar, double value) {
            return scalar == Scalar.FLOAT ? value : convert(scalar, value);
        }

        private static double apply(BinaryOperator operator, Scalar scalar, double left, double right) {
            boolean isFloat = scalar == Scalar.FLOAT;
            return switch (operator) {
                case MULTIPLY -> wrap(scalar, left * right);
                case DIVIDE -> isFloat ? left / right : wrap(scalar, (long) left / (long) right);
                case MODULO -> wrap(scalar, (long) left % (long) right);
                case ADD -> wrap(scalar, left + right);
                case SUBTRACT -> wrap(scalar, left - right);
                case SHIFT_LEFT -> wrap(scalar, (long) left << (long) right);
                case SHIFT_RIGHT -> scalar == Scalar.UINT ? (long) left >>> (long) right : (int) left >> (long) right;
                case BIT_AND -> wrap(scalar, (long) left & (long) right);
                case BIT_OR -> wrap(scalar, (long) left | (long) right);
                case BIT_XOR -> wrap(scalar, (long) left ^ (long) right);
                case LESS -> left < right ? 1.0 : 0.0;
                case LESS_EQUAL -> left <= right ? 1.0 : 0.0;
                case GREATER -> left > right ? 1.0 : 0.0;
                case GREATER_EQUAL -> left >= right ? 1.0 : 0.0;
                case EQUAL -> left == right ? 1.0 : 0.0;
                case NOT_EQUAL -> left != right ? 1.0 : 0.0;
                case AND -> left != 0.0 && right != 0.0 ? 1.0 : 0.0;
                case OR -> left != 0.0 || right != 0.0 ? 1.0 : 0.0;
                default -> throw new IllegalArgumentException("Unsupported " + operator);
            };
        }

        private static double[] builtin(String name, List<double[]> arguments) {
            double[] first = arguments.get(0);
            double[] value = new double[first.length];
            switch (name) {
                case "abs" -> {
                    for (int i = 0; i < value.length; i++) value[i] = Math.abs(first[i]);
                }
                case "min" -> {
                    double[] second = arguments.get(1);
                    for (int i = 0; i < value.length; i++) value[i] = Math.min(first[i], second[second.length == 1 ? 0 : i]);
                }
                case "normalize" -> {
                    double length = 0.0;
                    for (double component : first) length += component * component;
                    for (int i = 0; i < value.length; i++) value[i] = first[i] / Math.sqrt(length);
                }
                case "cross" -> {
                    double[] second = arguments.get(1);
                    value = new double[]{first[1] * second[2] - first[2] * second[1], first[2] * second[0] - first[0] * second[2], first[0] * second[1] - first[1] * second[0]};
                }
                default -> throw new IllegalArgumentException("Unsupported built-in " + name);
            }
            return value;
        }
    }

    private void compile(String label, AvelShaderTarget target, List<AvelEmittedShader> emitted) throws IOException, InterruptedException {
        if (!AvelShaderCompilers.isAvailable()) return;
        Path folder = Files.createDirectories(this.directory.resolve(label.replace(' ', '_') + System.nanoTime()));
        List<Path> files = new ArrayList<>();
        for (AvelEmittedShader stage : emitted) {
            Path file = AvelShaderCompilers.write(folder, "stage", stage);
            String error = AvelShaderCompilers.compile(file, target);
            assertNull(error, () -> label + ":\n" + error + AvelShaderCompilers.numbered(stage.text()));
            files.add(file);
        }
        String error = AvelShaderCompilers.link(files, target);
        assertNull(error, () -> label + " link:\n" + error);
    }
}

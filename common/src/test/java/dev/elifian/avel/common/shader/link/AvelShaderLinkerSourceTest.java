package dev.elifian.avel.common.shader.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Linker cases that start from AvelSL source, so the ids and calls are the ones the front end really produces. */
final class AvelShaderLinkerSourceTest {
    private static final String SHAPES = """
            target colorTex : RGBA8 output;
            interface Shape { float area(); }
            struct Square : Shape { float side; float area() { return side * side; } };
            struct Circle : Shape { float radius; float area() { return 3.0 * radius * radius; } };
            float scale(float x) { return x * 2.0; }
            vec3 scale(vec3 x) { return x * 3.0; }
            float twice<T : Shape>(T shape) { return scale(shape.area()); }
            """;

    @TempDir
    Path directory;

    private static AvelShaderModule check(String source) {
        AvelShaderSession.Result result = new AvelShaderSession(Map.of("main.avsl", source)::get, List.of()).check("main.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        return result.modules().get("main.avsl");
    }

    private static List<AvelLinkedShader> link(AvelShaderModule module, String pass) {
        Pass declared = module.passes().stream().filter(candidate -> candidate.name().equals(pass)).findFirst().orElseThrow();
        return AvelShaderLinker.link(List.of(module), declared.entries(), AvelShaderSpecialization.DEFAULTS);
    }

    @Test
    void overloadsGenericsAndInterfacesGetDistinctReadableNamesAndCompile() throws IOException, InterruptedException {
        AvelShaderModule module = check(SHAPES + """
                pass draw {
                    fragment {
                        float total = twice(Square(2.0)) + twice(Circle(1.0));
                        colorTex = vec4(scale(vec3(total)), 1.0);
                    }
                }
                """);
        AvelLinkedShader fragment = link(module, "draw").get(0);
        List<String> names = fragment.functions().stream().map(Function::id).map(fragment::name).toList();
        assertEquals(List.of("Square_area", "scale_float", "twice_Square", "Circle_area", "twice_Circle", "scale_vec3"), names);
        if (!AvelShaderCompilers.isAvailable()) return;
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            AvelEmittedShader emitted = AvelShaderEmitter.emit(List.of(fragment), target, AvelTestPrelude.HOST_UNIFORMS).get(0);
            String error = AvelShaderCompilers.compile(AvelShaderCompilers.write(this.directory, target.name(), emitted), target);
            assertNull(error, () -> target + ":\n" + error + AvelShaderCompilers.numbered(emitted.text()));
        }
    }

    @Test
    void aFunctionStoringToAnImageArgumentGetsOneInstancePerImageAndCompiles() throws IOException, InterruptedException {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                image front : RGBA16F size(8, 8, 8) keep;
                image back : RGBA16F size(8, 8, 8) keep;
                void spread(image3D destination, float value) { imageStore(destination, ivec3(compute.id), vec4(value)); }
                pass step groups(1, 1, 1) {
                    compute(8, 8, 8) {
                        if ((compute.id.z & 1u) == 0u) spread(front, imageLoad(back, ivec3(compute.id)).r);
                        else spread(back, imageLoad(front, ivec3(compute.id)).r);
                    }
                }
                """);
        AvelLinkedShader compute = link(module, "step").get(0);
        assertEquals(List.of("spread_front", "spread_back"), compute.functions().stream().map(Function::id).map(compute::name).toList());
        assertTrue(compute.functions().stream().allMatch(function -> function.parameters().size() == 1), compute.functions().toString());
        if (!AvelShaderCompilers.isAvailable()) return;
        AvelEmittedShader emitted = AvelShaderEmitter.emit(List.of(compute), AvelShaderTarget.GLSL_450, AvelTestPrelude.HOST_UNIFORMS).get(0);
        String error = AvelShaderCompilers.compile(AvelShaderCompilers.write(this.directory, "step", emitted), AvelShaderTarget.GLSL_450);
        assertNull(error, () -> error + AvelShaderCompilers.numbered(emitted.text()));
    }

    @Test
    void stageRulesApplyToCodeReachedThroughAnInterface() {
        AvelShaderModule module = check(SHAPES + """
                interface Cut { void apply(); }
                struct Hole : Cut { float x; void apply() { if (x > 0.5) discard; } };
                struct Paint : Cut { float x; void apply() { colorTex = vec4(x); } };
                void cut<T : Cut>(T value) { value.apply(); }
                pass holes draws(terrain_solid) {
                    vertex {
                        position = vertex.position;
                        cut(Hole(1.0));
                    }
                    fragment {
                        colorTex = vec4(0.0);
                    }
                }
                pass paint {
                    fragment {
                        cut(Paint(0.5));
                    }
                }
                """);
        AvelShaderLinkException exception = assertThrows(AvelShaderLinkException.class, () -> link(module, "holes"));
        assertEquals(1, exception.problems().size(), exception.problems()::toString);
        assertEquals(9, exception.problems().get(0).location().line());
        assertEquals("discard, which pass/holes/vertex cannot use", exception.problems().get(0).message());
        AvelLinkedShader paint = link(module, "paint").get(0);
        assertEquals(List.of("colorTex"), paint.entry().targets().stream().map(output -> output.target().name()).toList());
    }

    @Test
    void foldsAPassConditionWithTheLinkerRules() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                option bool SHADOWS = true;
                option int QUALITY = 2 values(1, 2, 3);
                pass shadow when(SHADOWS && QUALITY > 1) {
                    fragment {
                        colorTex = vec4(1.0);
                    }
                }
                """);
        Pass pass = module.passes().get(0);
        Literal folded = assertInstanceOf(Literal.class, AvelShaderLinker.fold(List.of(module), pass.condition(), AvelShaderSpecialization.DEFAULTS));
        assertTrue(folded.booleanValue());
        AvelShaderSpecialization low = new AvelShaderSpecialization(Map.of(module.options().get(1).id(), new Literal(AvelShaderType.INT, 1, pass.location())), Set.of(), null);
        assertEquals(false, ((Literal) AvelShaderLinker.fold(List.of(module), pass.condition(), low)).booleanValue());
    }

    @Test
    void aConditionReadingADimensionFoldsAtLoadBeforeAnyDimensionIsKnown() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                dimension NETHER = "minecraft:the_nether";
                dimension ELSEWHERE = "*";
                pass hot when(NETHER) {
                    fragment {
                        colorTex = vec4(1.0);
                    }
                }
                pass mild when(ELSEWHERE) {
                    fragment {
                        colorTex = vec4(0.5);
                    }
                }
                """);
        assertEquals(false, ((Literal) AvelShaderLinker.fold(List.of(module), module.passes().get(0).condition(), AvelShaderSpecialization.DEFAULTS)).booleanValue());
        assertEquals(true, ((Literal) AvelShaderLinker.fold(List.of(module), module.passes().get(1).condition(), AvelShaderSpecialization.DEFAULTS)).booleanValue());
    }

    @Test
    void foldLiveDecidesLiveOptionsByTheirValueAndNamesTheOnesItRead() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                option live bool RAIN = true;
                option live bool SNOW = false;
                option bool FANCY = false;
                const bool WET = RAIN || SNOW;
                pass puddles when(FANCY && WET) {
                    fragment {
                        colorTex = vec4(1.0);
                    }
                }
                pass drops when(WET) {
                    fragment {
                        colorTex = vec4(1.0);
                    }
                }
                """);
        SymbolId rain = module.options().get(0).id();
        SymbolId snow = module.options().get(1).id();
        AvelShaderLinker.LiveFold skipped = AvelShaderLinker.foldLive(List.of(module), module.passes().get(0).condition(), AvelShaderSpecialization.DEFAULTS);
        assertEquals(false, ((Literal) skipped.folded()).booleanValue());
        assertEquals(Set.of(), skipped.liveOptions());
        AvelShaderSpecialization dry = new AvelShaderSpecialization(Map.of(rain, new Literal(AvelShaderType.BOOL, 0, module.passes().get(1).location())), Set.of(), null);
        AvelShaderLinker.LiveFold drops = AvelShaderLinker.foldLive(List.of(module), module.passes().get(1).condition(), dry);
        assertEquals(false, ((Literal) drops.folded()).booleanValue());
        assertEquals(Set.of(rain, snow), drops.liveOptions());
        assertFalse(AvelShaderLinker.fold(List.of(module), module.passes().get(1).condition(), dry) instanceof Literal);
    }

    @Test
    void aFoldedConditionDropsTheTexturesOfTheBranchItSkips() {
        AvelShaderModule module = check("""
                target aTex : RGBA8;
                target bTex : RGBA8;
                target cTex : RGBA8;
                target dTex : RGBA8;
                target colorTex : RGBA8 output;
                option bool FOG = false;
                dimension NETHER = "minecraft:the_nether";
                pass draw {
                    fragment {
                        vec4 color = NETHER ? texture(aTex, screen.uv) : texture(bTex, screen.uv);
                        if (FOG && texture(cTex, screen.uv).r > 0.5) color *= 0.5;
                        if (!FOG || texture(dTex, screen.uv).r > 0.5) color *= 2.0;
                        colorTex = color;
                    }
                }
                """);
        String entry = module.passes().get(0).entries().get(0);
        Map<String, List<String>> sampled = Map.of("minecraft:overworld", List.of("bTex"), "minecraft:the_nether", List.of("aTex"));
        sampled.forEach((dimension, expected) -> {
            AvelLinkedShader linked = AvelShaderLinker.link(List.of(module), entry, new AvelShaderSpecialization(Map.of(), Set.of(), dimension));
            AvelShaderReflection reflection = AvelShaderReflector.reflect(List.of(linked), AvelShaderTarget.GLSL_450).get(0);
            List<String> reads = AvelShaderReflector.uses(List.of(reflection)).stream().filter(use -> use.usage() == AvelShaderReflection.Usage.SAMPLED).map(use -> use.id().name()).toList();
            assertEquals(expected, reads, dimension);
        });
    }

    @Test
    void variantKeyFollowsReachedOptionsAndTheDimension() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                option bool FOG = true;
                option bool BLOOM = false;
                dimension NETHER = "minecraft:the_nether";
                pass draw {
                    fragment {
                        colorTex = vec4(FOG ? 1.0 : 0.0, NETHER ? 1.0 : 0.0, 0.0, 1.0);
                    }
                }
                """);
        Map<String, AvelShaderModule> modules = Map.of(module.name(), module);
        SymbolId fog = module.options().get(0).id();
        SymbolId bloom = module.options().get(1).id();
        AvelShaderSpecialization nether = new AvelShaderSpecialization(Map.of(), Set.of(), "minecraft:the_nether");
        String entry = module.passes().get(0).entries().get(0);
        AvelShaderVariantKey key = AvelShaderLinker.link(List.of(module), entry, nether).variantKey();
        assertEquals(List.of("dimension=minecraft:the_nether", "main.avsl:FOG=true"), key.options());
        assertTrue(key.isCurrent(modules, new AvelShaderSpecialization(Map.of(bloom, new Literal(AvelShaderType.BOOL, 1, module.passes().get(0).location())), Set.of(), "minecraft:the_nether")));
        assertFalse(key.isCurrent(modules, new AvelShaderSpecialization(Map.of(fog, new Literal(AvelShaderType.BOOL, 0, module.passes().get(0).location())), Set.of(), "minecraft:the_nether")));
        assertFalse(key.isCurrent(modules, new AvelShaderSpecialization(Map.of(), Set.of(fog), "minecraft:the_nether")));
        assertFalse(key.isCurrent(modules, AvelShaderSpecialization.DEFAULTS));
    }

    @Test
    void previousFrameReadIsItsOwnTextureAndCompiles() throws IOException, InterruptedException {
        AvelShaderModule module = check("""
                target colorTex : RGBA8;
                target historyTex : RGBA8 output;
                pass accumulate {
                    fragment {
                        historyTex = texture(previous(historyTex), screen.uv) * 0.9 + texture(colorTex, screen.uv) * 0.1;
                    }
                }
                """);
        List<AvelLinkedShader> program = link(module, "accumulate");
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            AvelShaderReflection reflection = AvelShaderReflector.reflect(program, target).get(0);
            List<String> uses = AvelShaderReflector.uses(List.of(reflection)).stream().map(use -> use.id().name() + " " + use.usage() + " age " + use.age()).toList();
            assertEquals(List.of("historyTex COLOR_OUTPUT age 0", "historyTex SAMPLED age 1", "colorTex SAMPLED age 0"), uses);
            AvelShaderReflection.Resource previous = reflection.resource(new SymbolId(module.name(), "historyTex"), AvelShaderReflection.View.PREVIOUS);
            assertEquals("avel_previous_historyTex", previous.name());
            assertTrue(previous.binding() >= 0);
            if (!AvelShaderCompilers.isAvailable()) continue;
            AvelEmittedShader emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS).get(0);
            String error = AvelShaderCompilers.compile(AvelShaderCompilers.write(this.directory, "previous_" + target.name(), emitted), target);
            assertNull(error, () -> target + ":\n" + error + AvelShaderCompilers.numbered(emitted.text()));
        }
    }

    @Test
    void arrayLengthFromAnOptionFoldsPerVariant() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                option int SAMPLES = 4 values(2, 4, 8);
                pass blur {
                    fragment {
                        float weights[SAMPLES];
                        float total = 0.0;
                        for (int i = 0; i < weights.length(); i++) total += float(i);
                        colorTex = vec4(total);
                    }
                }
                """);
        SymbolId samples = module.options().get(0).id();
        AvelShaderSpecialization eight = new AvelShaderSpecialization(Map.of(samples, new Literal(AvelShaderType.INT, 8, module.passes().get(0).location())), Set.of(), null);
        AvelLinkedShader linked = AvelShaderLinker.link(List.of(module), module.passes().get(0).entries().get(0), eight);
        String text = AvelShaderEmitter.emit(List.of(linked), AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS).get(0).text();
        assertTrue(text.contains("[8]"), text);
        assertTrue(linked.variantKey().options().contains("main.avsl:SAMPLES=8"), linked.variantKey()::toString);
    }

    private static String fragmentText(List<AvelShaderModule> modules, Pass pass) {
        AvelLinkedShader fragment = AvelShaderLinker.link(modules, pass.entries(), AvelShaderSpecialization.DEFAULTS).get(0);
        return AvelShaderEmitter.emit(List.of(fragment), AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS).get(0).text();
    }

    @Test
    void aMaterialGroupHasTheSameNumberInEveryProgramOfThePack() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                blocks WATER("minecraft:water");
                blocks LEAVES("#minecraft:leaves");
                items TORCH("minecraft:torch");
                pass first { fragment { colorTex = vec4(float(WATER), float(LEAVES), float(TORCH), 1.0); } }
                pass second { fragment { colorTex = vec4(float(LEAVES), float(WATER), float(TORCH), 0.0); } }
                """);
        String first = fragmentText(List.of(module), module.passes().get(0));
        String second = fragmentText(List.of(module), module.passes().get(1));
        assertTrue(first.contains("vec4(1.0, 2.0, 1.0, 1.0)"), first);
        assertTrue(second.contains("vec4(2.0, 1.0, 1.0, 0.0)"), second);
    }

    @Test
    void anImportedMaterialGroupIsNumberedBeforeTheImporterAndFoldsInAnOptionCondition() {
        AvelShaderSession.Result result = new AvelShaderSession(Map.of(
                "lib.avsl", "blocks WATER(\"minecraft:water\");\nblocks SAND(\"minecraft:sand\");\n",
                "main.avsl", "import \"lib.avsl\";\ntarget colorTex : RGBA8 output;\nblocks LEAVES(\"#minecraft:leaves\");\noption int QUALITY = 2 values(1, 2, 3);\n"
                        + "pass leaves when(LEAVES == 3 && SAND == 2 && QUALITY > 1) { fragment { colorTex = vec4(float(WATER), float(LEAVES), 0.0, 1.0); } }\n"
                        + "pass other when(LEAVES == 1) { fragment { colorTex = vec4(0.0); } }\n")::get, List.of()).check("main.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        AvelShaderModule main = result.modules().get("main.avsl");
        Pass leaves = main.passes().get(0);
        Pass other = main.passes().get(1);
        assertTrue(((Literal) AvelShaderLinker.fold(modules, leaves.condition(), AvelShaderSpecialization.DEFAULTS)).booleanValue());
        assertFalse(((Literal) AvelShaderLinker.fold(modules, other.condition(), AvelShaderSpecialization.DEFAULTS)).booleanValue());
        assertTrue(fragmentText(modules, leaves).contains("vec4(1.0, 3.0, 0.0, 1.0)"));
    }

    @Test
    void aMaterialGroupTheShaderReadsEntersTheVariantKey() {
        AvelShaderModule module = check("""
                target colorTex : RGBA8 output;
                blocks WATER("minecraft:water");
                pass reads { fragment { colorTex = vec4(float(WATER)); } }
                pass plain { fragment { colorTex = vec4(0.5); } }
                """);
        assertTrue(link(module, "reads").get(0).variantKey().options().contains("#main.avsl:WATER=1"), link(module, "reads").get(0).variantKey()::toString);
        assertEquals(List.of(), link(module, "plain").get(0).variantKey().options());
    }
}

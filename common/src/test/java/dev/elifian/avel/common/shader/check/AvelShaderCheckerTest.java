package dev.elifian.avel.common.shader.check;

import static dev.elifian.avel.common.shader.check.AvelShaderTesting.all;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.clean;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.function;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.only;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.problems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.ir.AvelShaderIr;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AvelShaderCheckerTest {
    @Test
    void declarationsResolveInAnyOrder() {
        AvelShaderModule module = clean("""
                float first() { return second(Pair(SCALE, 1.0)); }
                float second(Pair pair) { return pair.a * pair.b; }
                struct Pair { float a; float b; };
                const float SCALE = 2.0;
                """);
        AvelShaderIr.Call call = only(function(module, "first").body(), AvelShaderIr.Call.class);
        assertEquals(new SymbolId("main.avsl", "second(main.avsl:Pair)"), call.function());
    }

    @Test
    void cyclicConstantsAreReported() {
        List<String> problems = problems("""
                const int A = B + 1;
                const int B = A + 1;
                """);
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("depends on itself")), problems::toString);
    }

    @Test
    void exactOverloadWinsOverConversion() {
        AvelShaderModule module = clean("""
                float pick(float x) { return x; }
                float pick(int x) { return 2.0; }
                float use() { return pick(3); }
                """);
        AvelShaderIr.Call call = only(function(module, "use").body(), AvelShaderIr.Call.class);
        assertEquals(new SymbolId("main.avsl", "pick(int)"), call.function());
        assertEquals(List.of("pick(float)", "pick(int)", "use()"), module.functions().stream().map(function -> function.id().name()).toList());
        assertEquals(List.of("pick", "pick", "use"), module.functions().stream().map(AvelShaderIr.Function::name).toList());
    }

    @Test
    void overloadNeedingConversionsInOppositeArgumentsIsAmbiguous() {
        List<String> problems = problems("""
                void mix2(float a, int b) {}
                void mix2(int a, float b) {}
                void use() { mix2(1, 2); }
                """);
        assertEquals(1, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("3: call of mix2(int, int) is ambiguous"), problems::toString);
    }

    @Test
    void builtinOverloadTakesVectorAndScalar() {
        AvelShaderModule module = clean("vec3 use(vec3 color) { return pow(max(color, 0.0), vec3(2.2)); }");
        List<AvelShaderIr.BuiltinCall> calls = all(function(module, "use").body(), AvelShaderIr.BuiltinCall.class);
        AvelShaderIr.BuiltinCall max = calls.stream().filter(call -> call.name().equals("max")).findFirst().orElseThrow();
        assertEquals(List.of(Numeric.vector(Scalar.FLOAT, 3), AvelShaderType.FLOAT), max.arguments().stream().map(AvelShaderIr.Expression::type).toList());
    }

    @Test
    void implicitConversionsBecomeConvertNodes() {
        AvelShaderModule module = clean("""
                float use(int count, uint mask) {
                    float scaled = count;
                    return scaled * count + mask;
                }
                """);
        List<AvelShaderIr.Convert> converts = all(function(module, "use").body(), AvelShaderIr.Convert.class);
        assertEquals(3, converts.size());
        for (AvelShaderIr.Convert convert : converts) assertEquals(AvelShaderType.FLOAT, convert.type());
        assertInstanceOf(AvelShaderIr.LocalRef.class, converts.get(0).value());
    }

    @Test
    void narrowingConversionIsRejected() {
        List<String> problems = problems("""
                int use(float x) {
                    int y = x;
                    return y;
                }
                """);
        assertEquals(List.of("2: cannot use float as int; convert it explicitly, like int(...)"), problems);
    }

    @Test
    void genericFunctionDispatchesStaticallyThroughItsBound() {
        AvelShaderModule module = clean("""
                interface Shape { float area(); }
                struct Square : Shape {
                    float side;
                    float area() { return side * side; }
                };
                float twice<T : Shape>(T shape) { return shape.area() * 2.0; }
                float use() { return twice(Square(3.0)); }
                """);
        AvelShaderIr.Call requirement = only(function(module, "twice").body(), AvelShaderIr.Call.class);
        assertEquals(new SymbolId("main.avsl", "Shape.area()"), requirement.function());
        AvelShaderIr.Call call = only(function(module, "use").body(), AvelShaderIr.Call.class);
        assertEquals(new SymbolId("main.avsl", "twice(#0)"), call.function());
        AvelShaderType.Struct square = assertInstanceOf(AvelShaderType.Struct.class, call.typeArguments().get(0));
        assertEquals("Square", square.name());
        assertEquals(List.of("main.avsl:Shape"), square.interfaces());
    }

    @Test
    void genericFunctionForwardsItsTypeParameterToAnotherGeneric() {
        AvelShaderModule module = clean("""
                interface Shape { float area(); }
                struct Square : Shape {
                    float side;
                    float area() { return side * side; }
                };
                float twice<T : Shape>(T shape) { return shape.area() * 2.0; }
                float four<T : Shape>(T shape) { return twice(shape) * 2.0; }
                float sameName<U : Shape>(U shape) { return four(shape); }
                float use() { return sameName(Square(3.0)); }
                """);
        AvelShaderIr.Call forward = only(function(module, "four").body(), AvelShaderIr.Call.class);
        assertEquals(new SymbolId("main.avsl", "twice(#0)"), forward.function());
        assertEquals("T", assertInstanceOf(AvelShaderType.Parameter.class, forward.typeArguments().get(0)).name());
        AvelShaderIr.Call renamed = only(function(module, "sameName").body(), AvelShaderIr.Call.class);
        assertEquals("U", assertInstanceOf(AvelShaderType.Parameter.class, renamed.typeArguments().get(0)).name());
    }

    @Test
    void anOptionOrAConstantOfOptionsSizesAnArray() {
        AvelShaderModule module = clean("""
                option int TAPS = 4 values(2, 4, 8);
                option bool WIDE = false;
                const int SPAN = WIDE ? TAPS * 2 : TAPS;
                float blur() {
                    float weights[SPAN];
                    for (int i = 0; i < weights.length(); i++) weights[i] = float(i);
                    float sum = 0.0;
                    for (int i = 0; i < TAPS; i++) sum += weights[i];
                    return sum;
                }
                """);
        AvelShaderIr.Local weights = all(function(module, "blur").body(), AvelShaderIr.Local.class).stream().filter(local -> local.name().equals("weights")).findFirst().orElseThrow();
        assertEquals(new AvelShaderType.Array(AvelShaderType.FLOAT, 2, "main.avsl:SPAN"), weights.type());
        assertTrue(all(function(module, "blur").body(), AvelShaderIr.GlobalRef.class).stream().anyMatch(global -> global.id().equals(new SymbolId("main.avsl", "SPAN"))), "length() reads SPAN");
    }

    @Test
    void anArraySizedByOptionsIsAtLeastOneForEveryValue() {
        List<String> problems = problems("""
                option int ZERO = 1 values(0, 1);
                option live int LIVE = 2 values(1, 2);
                option int TAPS = 4 values(2, 4);
                float a() { float w[ZERO]; return 0.0; }
                float b() { float w[LIVE]; return 0.0; }
                float c() { float w[TAPS + 1]; return 0.0; }
                float d() { float w[TAPS]; w = float[TAPS](1.0, 2.0); return 0.0; }
                """);
        assertEquals(List.of(
                "4: array size ZERO is 0 for some option values; it must be at least 1 for every value",
                "5: array size LIVE must fold from specialized options; live options and runtime values cannot size an array",
                "6: an array size that depends on options must name an int option or constant, like const int TAPS = SAMPLES * 2;",
                "7: an array sized by float[TAPS] has a length per variant and takes no constructor; fill it element by element"), problems);
    }

    @Test
    void genericArgumentMustImplementTheBound() {
        List<String> problems = problems("""
                interface Shape { float area(); }
                struct Dot { float x; };
                float twice<T : Shape>(T shape) { return shape.area() * 2.0; }
                float use() { return twice(Dot(1.0)); }
                """);
        assertEquals(1, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("4: no overload of twice takes (main.avsl:Dot)"), problems::toString);
    }

    @Test
    void missingAndMistypedInterfaceMethodsAreReported() {
        List<String> problems = problems("""
                interface Shape {
                    float area();
                    vec2 center();
                }
                struct Square : Shape {
                    float side;
                    int area() { return 1; }
                };
                """);
        assertEquals(2, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("5: ") && problems.get(0).contains("center"), problems::toString);
        assertTrue(problems.get(1).startsWith("7: ") && problems.get(1).contains("area"), problems::toString);
    }

    @Test
    void severalErrorsAreReportedWithTheirLines() {
        List<String> problems = problems("""
                float use(float x) {
                    float a = missing;
                    vec3 v = vec3(1.0);
                    v.xx = vec2(0.0);
                    bool b = x;
                    return a + v.x;
                }
                const int N = 1;
                void write() { N = 2; }
                """);
        assertEquals(List.of("2: unknown name missing", "4: cannot assign to swizzle .xx with a repeated component", "5: cannot use float as bool; convert it explicitly, like bool(...)", "9: N is read-only"), problems);
    }

    @Test
    void arraySizesFoldConstants() {
        AvelShaderModule module = clean("""
                const int BASE = 3;
                const ivec2 GRID = ivec2(BASE * 2, 4);
                float use() {
                    float values[GRID.x * GRID.y + 1];
                    return float(values.length());
                }
                """);
        AvelShaderIr.Declare declare = only(function(module, "use").body(), AvelShaderIr.Declare.class);
        assertEquals(new AvelShaderType.Array(AvelShaderType.FLOAT, 25), declare.local().type());
        AvelShaderIr.Literal length = only(function(module, "use").body(), AvelShaderIr.Literal.class);
        assertEquals(25.0, length.value());
    }

    @Test
    void fragmentTargetsComeFromTheCodeThroughCalledFunctions() {
        AvelShaderModule module = clean("""
                target colorTex : RGBA16F output;
                target lightTex : RGBA8;
                uniform float strength;
                vec3 light(vec2 uv) { return texture(lightTex, uv).rgb * strength; }
                void store(vec3 color) { colorTex = vec4(color, 1.0); }
                pass combine {
                    fragment {
                        store(light(screen.uv));
                    }
                }
                """);
        AvelShaderIr.Entry entry = module.entries().get(0);
        assertEquals(List.of("colorTex"), entry.targets().stream().map(output -> output.target().name()).toList());
    }

    @Test
    void bodyCannotRedeclareAParameter() {
        List<String> problems = problems("""
                float use(float x) {
                    float x = 2.0;
                    {
                        float x = 3.0;
                    }
                    return x;
                }
                """);
        assertEquals(List.of("2: 'x' is already a parameter of this function"), problems);
    }

    @Test
    void stageRulesApplyThroughCalls() {
        List<String> problems = problems("""
                target colorTex : RGBA8 output;
                void paint() { colorTex = vec4(1.0); }
                void cut() { discard; }
                pass draw draws(default) {
                    vertex {
                        paint();
                        cut();
                        position = vertex.position;
                    }
                    fragment {
                        colorTex = vec4(0.0);
                    }
                }
                """);
        assertEquals(2, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("6: paint() writes target colorTex"), problems::toString);
        assertTrue(problems.get(1).startsWith("7: cut() uses discard"), problems::toString);
    }

    @Test
    void aFunctionThatWritesATargetIsCalledOnlyFromFragmentBlocksOfPasses() {
        List<String> problems = problems("""
                target colorTex : RGBA8 output;
                void paint() { colorTex = vec4(1.0); }
                void paintTwice() { paint(); paint(); }
                pass draw draws(default) {
                    vertex {
                        paintTwice();
                        position = vertex.position;
                    }
                    fragment {
                        paintTwice();
                    }
                }
                pass fill groups(1) {
                    compute(1) {
                        paint();
                    }
                }
                layer backdrop {
                    paint();
                    screen.color = vec4(0.0);
                }
                """);
        assertEquals(List.of(
                "6: paintTwice() writes target colorTex, which only fragment blocks of passes can write",
                "15: paint() writes target colorTex, which only fragment blocks of passes can write",
                "19: paint() writes target colorTex, which only fragment blocks of passes can write"), problems);
    }

    @Test
    void interpolantsFlowFromVertexToFragment() {
        AvelShaderModule module = clean("""
                target colorTex : RGBA8 output;
                pass draw draws(default) {
                    vertex {
                        position = vertex.position;
                        out vec2 uv = vertex.uv0;
                        out flat int id = vertex.id;
                    }
                    fragment {
                        colorTex = vec4(uv, float(id), 1.0);
                    }
                }
                """);
        AvelShaderIr.Entry vertex = module.entries().get(0);
        AvelShaderIr.Entry fragment = module.entries().get(1);
        assertEquals(List.of("uv", "id"), vertex.outputs().stream().map(output -> output.local().name()).toList());
        assertEquals(List.of("uv", "id"), fragment.inputs().stream().map(input -> input.local().name()).toList());
        assertEquals(AvelShaderIr.Interpolation.FLAT, fragment.inputs().get(1).interpolation());
    }

    @Test
    void preprocessorIsRejectedAndOptionsReplaceIt() {
        List<String> problems = problems("""
                #define FAST
                option bool FAST = true;
                float use(float x) {
                    if (FAST) return x;
                    return x * x;
                }
                """);
        assertEquals(1, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("1: AvelSL has no preprocessor"), problems::toString);
    }

    @Test
    void materialGroupsAreIntConstants() {
        AvelShaderModule module = clean("""
                blocks WATER("minecraft:water", "#minecraft:fluids");
                items TORCH("minecraft:torch");
                entities UNDEAD("#minecraft:undead");
                bool use(ivec2 entity, int held) { return entity.x == WATER && held == TORCH || UNDEAD == 3; }
                """);
        assertEquals(List.of("WATER"), module.materials().stream().filter(material -> material.kind() == AvelShaderIr.MaterialKind.BLOCKS).map(material -> material.id().name()).toList());
        assertEquals(3, module.materials().size());
    }

    @Test
    void anIdOfAMissingModIsAccepted() {
        clean("blocks MACHINES(\"someunknownmod:machine\", \"#someunknownmod:machines\", \"someunknownmod:gear[facing=north|south]\");");
    }

    @Test
    void aMalformedIdIsAnErrorAtItsDeclaration() {
        List<String> problems = problems("""
                const int A = 1;
                blocks WATER("minecraft:water", "water", "minecraft:Stone");
                items BAD("minecraft:torch[lit=true]");
                """);
        assertEquals(List.of(
                "2: block id water is not namespace:path, #namespace:tag or namespace:path[property=value]; write it like minecraft:water",
                "2: block id minecraft:Stone is not namespace:path, #namespace:tag or namespace:path[property=value]; write it like minecraft:water",
                "3: item id minecraft:torch[lit=true] filters on properties, which only blocks have; drop the [...]"), problems);
    }

    @Test
    void aBlockListedTwiceNamesBothPlaces() {
        List<String> problems = problems("""
                blocks WATER("minecraft:water");
                blocks POOL("minecraft:sand", "minecraft:water");
                blocks TWICE("minecraft:lava", "minecraft:lava");
                """);
        assertEquals(List.of(
                "2: block minecraft:water is in WATER (main.avsl:1) and in POOL; it takes one id, so drop it from one of them",
                "3: block minecraft:lava is twice in TWICE; it takes one id, so drop it from one of them"), problems);
    }

    @Test
    void aBlockListedInTwoModulesNamesBothModules() {
        AvelShaderSession.Result result = new AvelShaderTesting()
                .file("lib.avsl", "blocks WATER(\"minecraft:water\");\n")
                .file("main.avsl", "import \"lib.avsl\";\nblocks POOL(\"minecraft:water\");\n")
                .check("main.avsl");
        assertEquals(List.of("2: block minecraft:water is in WATER (lib.avsl:1) and in POOL; it takes one id, so drop it from one of them"), AvelShaderTesting.describe(result.problems()));
    }

    @Test
    void aFixedNumberIsTheGroupIdAndOthersSkipIt() {
        AvelShaderModule module = clean("""
                blocks GRASS("minecraft:short_grass") = 2;
                blocks WATER("minecraft:water");
                blocks STONE("minecraft:stone");
                items TORCH("minecraft:torch") = 2;
                """);
        Map<String, Integer> ids = new HashMap<>();
        AvelShaderMaterials.ids(List.of(module)).forEach((id, number) -> ids.put(id.name(), number));
        assertEquals(Map.of("GRASS", 2, "WATER", 1, "STONE", 3, "TORCH", 2), ids);
    }

    @Test
    void twoGroupsOfAKindCannotShareANumber() {
        List<String> problems = problems("""
                blocks GRASS("minecraft:short_grass") = 7;
                blocks FERN("minecraft:fern") = 7;
                entities ZOMBIE("minecraft:zombie") = 7;
                """);
        assertEquals(List.of("2: FERN takes number 7, which GRASS (main.avsl:1) already has; a number names one group"), problems);
    }

    @Test
    void blockStatesClashOnlyWhenTheyOverlap() {
        clean("""
                blocks UPRIGHT("minecraft:oak_log[axis=y]");
                blocks SIDEWAYS("minecraft:oak_log[axis=x|z]");
                """);
        List<String> problems = problems("""
                blocks UPRIGHT("minecraft:oak_log[axis=y]");
                blocks ANY("minecraft:oak_log");
                """);
        assertEquals(1, problems.size(), problems::toString);
        assertTrue(problems.get(0).startsWith("2: block minecraft:oak_log is in UPRIGHT (main.avsl:1) and in ANY"), problems::toString);
    }
}

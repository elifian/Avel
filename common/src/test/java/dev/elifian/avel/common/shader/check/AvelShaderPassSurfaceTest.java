package dev.elifian.avel.common.shader.check;

import static dev.elifian.avel.common.shader.check.AvelShaderTesting.all;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.clean;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.only;
import static dev.elifian.avel.common.shader.check.AvelShaderTesting.problems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dispatch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.PassKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Size;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class AvelShaderPassSurfaceTest {
    private static final String GEOMETRY_NAMES = Arrays.stream(AvelGraphGeometry.values()).map(geometry -> geometry.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));

    @Test
    void stageBlocksDecideThePassKind() {
        AvelShaderModule module = clean("""
                target colorTex : RGBA8 output;
                image counts : R8 size(8, 8);
                pass draw draws(terrain_solid) {
                    vertex { position = vertex.position; }
                    fragment { colorTex = vec4(1.0); }
                }
                pass post {
                    fragment { colorTex = texture(colorTex, screen.uv); }
                }
                pass fill groups(counts) {
                    compute(4, 4) { imageStore(counts, ivec2(compute.id.xy), vec4(1.0)); }
                }
                """);
        assertEquals(List.of(PassKind.SCENE, PassKind.FULLSCREEN, PassKind.COMPUTE), module.passes().stream().map(Pass::kind).toList());
        Pass draw = module.passes().get(0);
        assertEquals(Set.of(AvelGraphGeometry.TERRAIN_SOLID), draw.geometry());
        assertEquals(Pass.MAIN_VIEW, draw.view());
        assertEquals(AvelGraphDepthTest.HOST, draw.depthTest());
        assertEquals(AvelGraphBlend.HOST, draw.blend());
        Pass post = module.passes().get(1);
        assertEquals(AvelGraphBlend.OFF, post.blend());
        assertEquals(AvelGraphDepthTest.OFF, post.depthTest());
        assertEquals(AvelGraphViewport.FULL, post.viewport());
        assertEquals(new Dispatch.Texels(new AvelGraphSize.Fixed(8, 8, 1), 4, 4, 1), module.passes().get(2).dispatch());
    }

    @Test
    void passAttributesBecomeTypedFields() {
        AvelShaderModule module = clean("""
                target colorTex : RGBA8 output;
                target maskTex : RGBA8 mipmaps;
                buffer args size(12) {
                    uint counts[3];
                };
                option bool FANCY = true;
                pass draw when(FANCY) view(shadow) draws(default) depth(less_equal, readonly) blend(alpha, maskTex: SRC_ALPHA ONE) mipmaps(maskTex) {
                    vertex { position = vertex.position; }
                    fragment { colorTex = vec4(1.0); maskTex = vec4(0.5); }
                }
                pass corner scale(0.5, 0.5, 0.0) blend(ONE ONE ONE ZERO) {
                    fragment { colorTex = vec4(0.0); }
                }
                pass counted groups(4, 2) {
                    compute(8, 8) { }
                }
                pass sparse scale(0.25, 0.5) {
                    compute(8, 4) { }
                }
                pass indirect groups(args, 4) {
                    compute(8) { }
                }
                """);
        Pass draw = module.passes().get(0);
        SymbolId mask = new SymbolId("main.avsl", "maskTex");
        assertEquals("FANCY", only(draw.condition(), GlobalRef.class).id().name());
        assertEquals("shadow", draw.view());
        assertTrue(draw.isDefaultGeometry());
        assertEquals(Set.of(), draw.geometry());
        assertEquals(new AvelGraphDepthTest(AvelGraphDepthTest.Compare.LESS_EQUAL, false), draw.depthTest());
        assertEquals(AvelGraphBlend.ALPHA, draw.blend());
        assertEquals(Map.of(mask, new AvelGraphBlend(AvelGraphBlend.Factor.SRC_ALPHA, AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.SRC_ALPHA, AvelGraphBlend.Factor.ONE)), draw.targetBlends());
        assertEquals(List.of(mask), draw.mipmaps());
        Pass corner = module.passes().get(1);
        assertEquals(new AvelGraphViewport(0.5f, 0.5f, 0.0f), corner.viewport());
        assertEquals(new AvelGraphBlend(AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.ONE, AvelGraphBlend.Factor.ZERO), corner.blend());
        assertEquals(new Dispatch.Groups(4, 2, 1), module.passes().get(2).dispatch());
        assertEquals(new Dispatch.Texels(new AvelGraphSize.Scaled(0.25f, 0.5f), 8, 4, 1), module.passes().get(3).dispatch());
        assertEquals(new Dispatch.Indirect(new SymbolId("main.avsl", "args"), 4), module.passes().get(4).dispatch());
    }

    @Test
    void passAttributesThatContradictThePassAreErrors() {
        List<String> problems = problems("""
                target colorTex : RGBA8 output;
                target plainTex : RGBA8;
                pass a draws(terrain_solid) frobnicate(1) { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }
                pass b draws(sky, default) { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }
                pass c draws(sky) draws(celestial) { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }
                pass d { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }
                pass e draws(sky) { fragment { colorTex = vec4(1.0); } }
                pass f groups(2) { fragment { colorTex = vec4(1.0); } }
                pass g { compute(8) { } }
                pass h groups(2) scale(0.5, 0.5) { compute(8) { } }
                pass i view(side) depth(sometimes) draws(clouds) { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }
                pass j blend(alpha, add, plainTex: off, colorTex: off, colorTex: alpha, colorTex: MAGIC ONE) { fragment { colorTex = vec4(1.0); } }
                pass k mipmaps(colorTex, nothing) { fragment { colorTex = vec4(1.0); } }
                pass l scale(0.75, 0.5, 0.0) { fragment { colorTex = vec4(1.0); } }
                pass m groups(colorTex, 2) { compute(8) { } }
                pass n draws(skies) { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }
                """);
        assertEquals(List.of(
                "3: unknown pass attribute frobnicate; passes take when, draws, view, depth, blend, mipmaps, groups, scale and once",
                "4: draws(default) takes every class no other pass draws and lists nothing else",
                "5: pass c already has draws(...)",
                "6: pass d has a vertex block but draws nothing; name its geometry with draws(...)",
                "7: pass e is a fullscreen pass (it has no vertex block) and takes no draws(...)",
                "8: pass f is a fullscreen pass (it has no vertex block) and takes no groups(...)",
                "9: compute pass g needs groups(...) or scale(...)",
                "10: compute pass h takes groups(...) or scale(...), not both",
                "11: view takes main or shadow",
                "11: depth takes off, or a test (never, less, equal, less_equal, greater, not_equal, greater_equal, always) optionally followed by readonly",
                "12: blend gives pass j two blends; name the target of the second, like blend(alpha, maskTex: off)",
                "12: blend names plainTex, which pass j does not write",
                "12: blend names colorTex twice",
                "12: blend takes off, alpha, add, or two or four factors like SRC_ALPHA ONE_MINUS_SRC_ALPHA, 'MAGIC ONE' is none of these",
                "13: target colorTex has no mip levels; declare it with mipmaps",
                "13: mipmaps names nothing, which is not a target",
                "14: scale on a fullscreen pass takes the covered fraction and optionally its corner, inside the target, like scale(0.5) or scale(0.5, 0.5, 0.0)",
                "15: groups(colorTex) runs one invocation per texel and needs one target or image of a single size",
                "16: unknown geometry skies; draws takes default or " + GEOMETRY_NAMES), problems);
    }

    @Test
    void targetAttributesBecomeSizesAndClears() {
        AvelShaderModule module = clean("""
                option bool HALF = false;
                target colorTex : RGBA8 output;
                target smallTex : RGBA16F scale(0.5, 0.5) when(HALF) scale(1.0, 1.0) clear(0.0, 0.0, 0.0, 1.0);
                target fixedTex : RGBA16F size(256, 128) keep;
                target fogTex : RGBA8 clear(fog) mipmaps;
                target shadowColor : RGBA8 shadow;
                """);
        Map<String, Resource> resources = new HashMap<>();
        for (Resource resource : module.resources()) resources.put(resource.id().name(), resource);
        Resource color = resources.get("colorTex");
        assertEquals(List.of(AvelGraphSize.RENDER), color.sizes().stream().map(Size::size).toList());
        assertEquals(AvelGraphClear.TRANSPARENT, color.clear());
        assertTrue(color.isOutput());
        Resource small = resources.get("smallTex");
        assertEquals(List.of(new AvelGraphSize.Scaled(0.5f, 0.5f), new AvelGraphSize.Scaled(1.0f, 1.0f)), small.sizes().stream().map(Size::size).toList());
        assertEquals("HALF", only(small.sizes().get(0).condition(), GlobalRef.class).id().name());
        assertNull(small.sizes().get(1).condition());
        assertEquals(new AvelGraphClear.Color(0.0f, 0.0f, 0.0f, 1.0f), small.clear());
        assertEquals(List.of(new Size(new AvelGraphSize.Fixed(256, 128, 1), null)), resources.get("fixedTex").sizes());
        assertEquals(AvelGraphClear.KEEP, resources.get("fixedTex").clear());
        assertEquals(AvelGraphClear.FOG, resources.get("fogTex").clear());
        assertTrue(resources.get("fogTex").hasMipmaps());
        assertEquals(List.of(new Size(new AvelGraphSize.ShadowMap("shadow"), null)), resources.get("shadowColor").sizes());
    }

    @Test
    void targetImageAndBufferAttributeErrors() {
        List<String> problems = problems("""
                target a : RGBA8 when(true);
                target b : RGBA8 scale(0.5, 0.5) size(4, 4);
                target c : RGBA8 shadow size(4, 4);
                target d : RGBA8 keep clear(fog);
                target e : RGBA8 keep(1) keep;
                target f : RGBA8 glow;
                target g : RGBA8 shadow output;
                target h : RGBA8 clear(1.0, 0.5);
                target i : RGBA8 size(0, 4);
                image j : R8;
                buffer k {
                    uint values[4];
                };
                """);
        assertEquals(List.of(
                "1: when(...) on a target picks the scale(...) or size(...) right before it",
                "2: size(...) after a size without when(...) is never used",
                "2: target b takes scale(...) or size(...), not both",
                "3: shadow target c has the size of the shadow map and takes no scale(...) or size(...)",
                "4: target d cannot both keep last frame's contents and clear them",
                "5: keep takes no arguments",
                "5: target e already has keep",
                "6: unknown target attribute glow; targets take scale, size, when, shadow, keep, clear, mipmaps, output and surface",
                "7: shadow target g cannot be the frame output",
                "8: clear takes fog or four numbers: red, green, blue and alpha",
                "9: size takes two positive whole numbers",
                "10: an image needs a size(width, height), size(width, height, depth) or scale(x, y)",
                "11: buffer k needs size(bytes), or with scale(x, y) size(bytes per pixel)"), problems);
    }

    @Test
    void dimensionsAreBooleansInCodeConditionsAndSizes() {
        AvelShaderModule module = clean("""
                target colorTex : RGBA8 output;
                dimension NETHER = "minecraft:the_nether";
                dimension OTHER = "*";
                target hotTex : RGBA8 scale(0.5, 0.5) when(NETHER);
                pass draw when(!OTHER) {
                    fragment { colorTex = vec4(NETHER ? 1.0 : 0.0); hotTex = vec4(0.0); }
                }
                """);
        assertEquals(List.of(List.of("minecraft:the_nether"), List.of("*")), module.dimensions().stream().map(dimension -> dimension.ids()).toList());
        assertEquals("OTHER", only(module.passes().get(0).condition(), GlobalRef.class).id().name());
        Resource hot = module.resources().stream().filter(resource -> resource.id().name().equals("hotTex")).findFirst().orElseThrow();
        assertEquals("NETHER", only(hot.sizes().get(0).condition(), GlobalRef.class).id().name());
        GlobalRef use = all(module.entries(), GlobalRef.class).stream().filter(reference -> reference.id().name().equals("NETHER")).findFirst().orElseThrow();
        assertEquals(new GlobalRef(new SymbolId("main.avsl", "NETHER"), AvelShaderType.BOOL, 0, use.location()), use);
        assertEquals(List.of("1: dimension id nether is not a namespaced id like minecraft:the_nether, or * for every other dimension"), problems("dimension BAD = \"nether\";\n"));
    }

    @Test
    void previousReadsLastFrameAndIsReadOnly() {
        AvelShaderModule module = clean("""
                target colorTex : RGBA8 output;
                target historyTex : RGBA16F;
                uniform float strength;
                pass accumulate {
                    fragment {
                        historyTex = texture(previous(historyTex), screen.uv) * strength;
                        colorTex = vec4(1.0);
                    }
                }
                """);
        GlobalRef previous = all(module.entries(), GlobalRef.class).stream().filter(reference -> reference.age() == 1).findFirst().orElseThrow();
        assertEquals(new SymbolId("main.avsl", "historyTex"), previous.id());
        assertEquals(6, previous.location().line());
        List<String> problems = problems("""
                target colorTex : RGBA8 output;
                uniform float strength;
                pass p {
                    fragment {
                        previous(colorTex) = vec4(1.0);
                        colorTex = texture(previous(strength), screen.uv);
                        colorTex = texture(previous(colorTex, colorTex), screen.uv);
                    }
                }
                """);
        assertEquals(List.of(
                "5: previous(...) is last frame's contents and read-only; write the target itself",
                "6: previous takes one target, like previous(historyTex)",
                "7: previous takes one target, like previous(historyTex)"), problems);
    }

    @Test
    void theFrameHasExactlyOneResult() {
        assertEquals(List.of("2: target b is a second frame output; a in main.avsl already is"), problems("target a : RGBA8 output;\ntarget b : RGBA8 output;\npass p { fragment { a = vec4(1.0); b = vec4(1.0); } }\n"));
        assertEquals(List.of("3: pass show writes screen.color, but target a is already the frame output"), problems("target a : RGBA8 output;\npass p { fragment { a = vec4(1.0); } }\npass show { fragment { screen.color = texture(a, screen.uv); } }\n"));
        assertEquals(List.of(), problems("option bool SHOW = false;\ntarget a : RGBA8 output;\npass p { fragment { a = vec4(1.0); } }\npass show when(SHOW) { fragment { screen.color = texture(a, screen.uv); } }\n"));
        assertEquals(List.of("1: the frame has no result; mark a target output or write screen.color in a pass"), problems("target a : RGBA8;\npass p { fragment { a = vec4(1.0); } }\n"));
    }

    @Test
    void twoScenePassesDrawAClassOnlyWhenTheirConditionsExcludeEachOther() {
        String body = " { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }";
        List<String> problems = problems("target colorTex : RGBA8 output;\n"
                + "option bool FANCY = true;\n"
                + "option int MODE = 0 values(0, 1, 2);\n"
                + "dimension nether = \"minecraft:the_nether\";\n"
                + "pass a draws(terrain_solid, entities)" + body + "\n"
                + "pass b draws(terrain_solid)" + body + "\n"
                + "pass c draws(entities) when(FANCY)" + body + "\n"
                + "pass d draws(clouds) when(MODE == 1)" + body + "\n"
                + "pass e draws(clouds) when(MODE == 2)" + body + "\n"
                + "pass f draws(sky) when(nether)" + body + "\n"
                + "pass g draws(sky) when(!nether)" + body + "\n"
                + "pass h draws(lines) when(FANCY && MODE == 1)" + body + "\n"
                + "pass i draws(lines) when(!FANCY || MODE != 1)" + body + "\n"
                + "pass j draws(weather) when(FANCY || MODE == 2)" + body + "\n"
                + "pass k draws(weather) when(!FANCY && MODE != 1)" + body + "\n"
                + "pass l draws(default)" + body + "\n");
        String advice = "; give one of them a when(...) that excludes the other";
        assertEquals(List.of(
                "6: passes a and b both draw terrain_solid in view main" + advice,
                "7: passes a and c both draw entities in view main" + advice,
                "15: passes j and k both draw weather in view main" + advice), problems);
    }

    @Test
    void conditionsOnLiveOptionsAreLeftToTheLoader() {
        String body = " { vertex { position = vertex.position; } fragment { colorTex = vec4(1.0); } }";
        assertEquals(List.of(), problems("target colorTex : RGBA8 output;\noption live bool FANCY = true;\npass a draws(entities) when(FANCY)" + body + "\npass b draws(entities)" + body + "\n"));
    }
}

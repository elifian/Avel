package dev.elifian.avel.common.avsl.compile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.properties.AvelPackFeatures;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.pack.properties.directive.AvelProgramDirectives.BoundResource;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvslPackLoadingTest {
    private static final String FINAL_PASS = "pass final { fragment { screen.color = texture(sceneTex, screen.uv); } }\n";

    @TempDir
    Path root;

    private void writePack(String avsl) throws IOException {
        write("avel.json5", "{ format: 2, source: \"pack.avsl\" }");
        write("pack.avsl", avsl);
    }

    private void write(String path, String text) throws IOException {
        Path file = this.root.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private AvelPack load(Map<String, String> values) throws Exception {
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            return AvelPackLoader.load(source, values, null);
        }
    }

    private String problems() {
        AvelPackException exception = assertThrows(AvelPackException.class, () -> load(Map.of()));
        return String.join("\n", exception.problems());
    }

    private static AvelProgramSource program(AvelPack pack, AvelProgramKind kind, int index) {
        return pack.program(AvelDimension.ROOT, new AvelProgramId(kind, index));
    }

    @Test
    void fragmentWritesBecomeDrawBuffersInFirstWriteOrder() throws Exception {
        writePack("""
                target albedoTex : RGBA8;
                target sceneTex : RGBA16F;
                pass gbuffers.basic {
                    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }
                    fragment {
                        sceneTex = vec4(1.0);
                        albedoTex.rgb = vec3(0.5);
                    }
                }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        assertArrayEquals(new int[] {1, 0}, pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC)).directives().drawBuffers());
    }

    @Test
    void stageTakesOnlyTheOverloadsItCalls() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                vec3 facing() { return vertex.normal; }
                vec3 facing(vec3 normal) { return normal * 0.5 + 0.5; }
                pass gbuffers.basic {
                    vertex {
                        position = projectionMatrix * modelViewMatrix * vertex.position;
                        out vec3 normal = facing();
                    }
                    fragment { sceneTex = vec4(facing(normal), 1.0); }
                }
                """ + FINAL_PASS);
        String fragment = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.contains("facing(vec3 normal)"), fragment);
        assertFalse(fragment.contains("facing()"), fragment);
    }

    @Test
    void overloadCalledBeforeItsDefinitionIsPrototyped() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                vec3 shift(vec3 p, bool far) { return far ? p * 2.0 : p; }
                vec3 shift(vec3 p) { return shift(p, false); }
                vec3 shift(vec3 p, int steps) { return steps > 0 ? shift(p) : p; }
                pass gbuffers.basic {
                    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }
                    fragment { sceneTex = vec4(shift(vec3(1.0)), 1.0); }
                }
                """ + FINAL_PASS);
        String fragment = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC)).stage(AvelShaderStage.FRAGMENT);
        int prototype = fragment.indexOf("vec3 shift(vec3 p);");
        assertTrue(prototype >= 0 && prototype < fragment.indexOf("vec3 shift(vec3 p, int steps)"), fragment);
    }

    @Test
    void structVaryingFollowsItsStructInBothStages() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                struct Fog { vec3 color; };
                pass gbuffers.basic {
                    vertex {
                        position = projectionMatrix * modelViewMatrix * vertex.position;
                        out flat Fog fog = Fog(vec3(1.0));
                    }
                    fragment { sceneTex = vec4(fog.color, 1.0); }
                }
                """ + FINAL_PASS);
        AvelProgramSource program = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC));
        String vertex = program.stage(AvelShaderStage.VERTEX);
        String fragment = program.stage(AvelShaderStage.FRAGMENT);
        assertTrue(vertex.indexOf("struct Fog") >= 0 && vertex.indexOf("struct Fog") < vertex.indexOf("out flat Fog fog"), vertex);
        assertTrue(fragment.indexOf("struct Fog") >= 0 && fragment.indexOf("struct Fog") < fragment.indexOf("in flat Fog fog"), fragment);
    }

    @Test
    void floatOptionTakesValuesWrittenWithATrailingDot() throws Exception {
        writePack("""
                option float GLOW = 1. values(0.5, 1., 2.);
                """ + FINAL_PASS);
        assertEquals("2.0", load(Map.of("GLOW", "2.0")).options().value("GLOW"));
    }

    @Test
    void geometryBlockReadsVertexOutputsAsArraysAndFeedsTheFragment() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                pass gbuffers.basic {
                    vertex {
                        position = projectionMatrix * modelViewMatrix * vertex.position;
                        out vec2 uv = vertex.uv0;
                    }
                    geometry(triangles, triangle_strip, 3) {
                        for (int i = 0; i < 3; i++) {
                            out vec2 cornerUv = uv[i];
                            position = position[i] + vec4(0.0, 0.0, float(geometry.primitive), 0.0);
                            EmitVertex();
                        }
                        EndPrimitive();
                    }
                    fragment { sceneTex = vec4(cornerUv, 0.0, 1.0); }
                }
                """ + FINAL_PASS);
        AvelProgramSource program = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC));
        String geometry = program.stage(AvelShaderStage.GEOMETRY);
        assertTrue(geometry.contains("in vec2 uv[];") && geometry.contains("out vec2 cornerUv;"), geometry);
        assertTrue(geometry.contains("layout(triangles) in;") && geometry.contains("layout(triangle_strip, max_vertices = 3) out;"), geometry);
        assertTrue(geometry.contains("gl_Position = gl_in[i].gl_Position + vec4(0.0, 0.0, float(gl_PrimitiveIDIn), 0.0);"), geometry);
        String fragment = program.stage(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.contains("in vec2 cornerUv;") && !fragment.contains("in vec2 uv;"), fragment);
    }

    @Test
    void tessellationBlocksPassPerVertexArraysAlong() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                pass gbuffers.basic {
                    vertex {
                        position = projectionMatrix * modelViewMatrix * vertex.position;
                        out vec2 uv = vertex.uv0;
                    }
                    tessControl(3) {
                        out vec2 patchUv[];
                        patchUv[tess.invocation] = uv[tess.invocation];
                        position[tess.invocation] = position[tess.invocation];
                        tess.outer[0] = 4.0;
                    }
                    tessEvaluation(triangles, equal_spacing, ccw) {
                        out vec2 surfaceUv = patchUv[0] * tess.coord.x + patchUv[1] * tess.coord.y + patchUv[2] * tess.coord.z;
                        position = position[0] * tess.coord.x + position[1] * tess.coord.y + position[2] * tess.coord.z;
                    }
                    fragment { sceneTex = vec4(surfaceUv, 0.0, 1.0); }
                }
                """ + FINAL_PASS);
        AvelProgramSource program = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_BASIC));
        String control = program.stage(AvelShaderStage.TESS_CONTROL);
        assertTrue(control.contains("layout(vertices = 3) out;") && control.contains("in vec2 uv[];") && control.contains("out vec2 patchUv[];"), control);
        assertTrue(control.contains("gl_out[gl_InvocationID].gl_Position = gl_in[gl_InvocationID].gl_Position;") && control.contains("gl_TessLevelOuter[0] = 4.0;"), control);
        String evaluation = program.stage(AvelShaderStage.TESS_EVALUATION);
        assertTrue(evaluation.contains("layout(triangles, equal_spacing, ccw) in;") && evaluation.contains("in vec2 patchUv[];") && !evaluation.contains("patchUv[][]"), evaluation);
        assertTrue(evaluation.contains("gl_Position = gl_in[0].gl_Position * gl_TessCoord.x"), evaluation);
        assertTrue(program.stage(AvelShaderStage.FRAGMENT).contains("in vec2 surfaceUv;"));
    }

    @Test
    void primitiveBlockMisuseIsRejected() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                pass gbuffers.basic {
                    vertex { position = vertex.position; out vec2 uv = vertex.uv0; }
                    geometry(points, points, 1) { out vec2 uv = uv[0]; EmitVertex(); }
                    fragment { sceneTex = vec4(uv, 0.0, 1.0); }
                }
                pass composite.blur {
                    geometry(triangles, triangle_strip, 3) { EmitVertex(); }
                    fragment { sceneTex = texture(sceneTex, screen.uv); }
                }
                """ + FINAL_PASS);
        String problems = problems();
        assertTrue(problems.contains("pack.avsl:4: out uv has the name of an input of this block"), problems);
        assertTrue(problems.contains("pass composite.blur can't have tessellation or geometry blocks"), problems);
    }

    @Test
    void shadowPassWritesShadowTargetsThatLaterPassesSample() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                target shadowTint : RGBA8 shadow clear(1.0, 1.0, 1.0, 1.0);
                target shadowNormal : RGBA16F shadow;
                pass shadow {
                    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }
                    fragment {
                        shadowNormal = vec4(0.0, 1.0, 0.0, 1.0);
                        shadowTint = vec4(0.2, 0.4, 0.8, 1.0);
                    }
                }
                pass composite.light { fragment { sceneTex = texture(shadowTint, screen.uv) + texture(shadowNormal, screen.uv); } }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        assertArrayEquals(new int[] {1, 0}, pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.SHADOW)).directives().drawBuffers());
        assertEquals("shadowcolor0", program(pack, AvelProgramKind.COMPOSITE, 0).directives().boundResources().get("shadowTint").uniform());
        assertEquals("shadowcolor1", program(pack, AvelProgramKind.COMPOSITE, 0).directives().boundResources().get("shadowNormal").uniform());
        assertEquals("RGBA16F", pack.constants().raw("shadowcolor1Format"));
        assertEquals("1.0, 1.0, 1.0, 1.0", pack.constants().raw("shadowcolor0ClearColor"));
        assertEquals("RGBA16F", pack.constants().raw("colortex0Format"));
    }

    @Test
    void shadowTargetsAndScreenTargetsKeepToTheirPasses() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                target shadowTint : RGBA8 shadow;
                pass shadow {
                    vertex { position = vertex.position; }
                    fragment { sceneTex = vec4(1.0); }
                }
                pass composite.light { fragment { shadowTint = vec4(1.0); sceneTex = texture(shadowTint, screen.uv); } }
                """ + FINAL_PASS);
        String problems = problems();
        assertTrue(problems.contains("pack.avsl:5: can't write sceneTex here: the shadow pass writes shadow targets"), problems);
        assertTrue(problems.contains("pack.avsl:7: can't write shadowTint here: only shadow and shadowcomp passes write shadow targets"), problems);
    }

    @Test
    void fetchingRawShadowDepthNeedsNoSeparateSamplers() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                pass composite.light { fragment { sceneTex = vec4(texelFetch(shadowtex0, ivec2(textureSize(shadowtex1, 0) / 2), 0).r); } }
                """ + FINAL_PASS);
        assertTrue(AvelPackFeatures.missingRequiredFeatures(load(Map.of()).properties(), Set.of()).isEmpty());
    }

    @Test
    void filteringRawShadowDepthNeedsSeparateSamplers() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                pass composite.light { fragment { sceneTex = texture(shadowtex0, screen.uv); } }
                """ + FINAL_PASS);
        assertTrue(AvelPackFeatures.missingRequiredFeatures(load(Map.of()).properties(), Set.of()).contains(AvelPackFeature.SEPARATE_HARDWARE_SAMPLERS));
    }

    @Test
    void targetsSampledInsideFunctionsAreBound() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                target historyTex : RGBA16F keep;
                vec4 history(vec2 uv) { return texture(historyTex, uv); }
                pass composite.blend {
                    fragment { sceneTex = mix(texture(sceneTex, screen.uv), history(screen.uv), 0.5); }
                }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        assertNotNull(program(pack, AvelProgramKind.COMPOSITE, 0).directives().boundResources().get("historyTex"));
    }

    @Test
    void targetsNamedByMacrosAreBound() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                target historyTex : RGBA16F keep;
                #define HISTORY historyTex
                pass composite.blend {
                    fragment { sceneTex = mix(texture(sceneTex, screen.uv), texture(HISTORY, screen.uv), 0.5); }
                }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        assertNotNull(program(pack, AvelProgramKind.COMPOSITE, 0).directives().boundResources().get("historyTex"));
    }

    @Test
    void declarationsMayFollowTheirUsersAcrossFiles() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                vec4 brighten(vec4 color) { return color * gain(); }
                import "lib/gain.avsl";
                pass composite.brighten {
                    fragment { sceneTex = brighten(texture(sceneTex, screen.uv)); }
                }
                """ + FINAL_PASS);
        write("lib/gain.avsl", """
                const vec3[2] levels = vec3[2](
                    vec3(1.0),
                    vec3(2.0)
                );
                float gain() { return levels[1].x; }
                """);
        String fragment = program(load(Map.of()), AvelProgramKind.COMPOSITE, 0).stage(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.indexOf("float gain()") < fragment.indexOf("vec4 brighten("), fragment);
    }

    @Test
    void overloadsComeBeforeTheOverloadsThatCallThem() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                vec2 offset(vec2 uv, vec2 size) { return uv * size; }
                vec2 offset(sampler2D atlas, vec2 uv) { return offset(uv, vec2(textureSize(atlas, 0))); }
                pass composite.shift {
                    fragment { sceneTex = vec4(offset(sceneTex, screen.uv), 0.0, 1.0); }
                }
                """ + FINAL_PASS);
        String fragment = program(load(Map.of()), AvelProgramKind.COMPOSITE, 0).stage(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.indexOf("vec2 offset(vec2 uv") < fragment.indexOf("vec2 offset(sampler2D atlas"), fragment);
    }

    @Test
    void whenDropsPassWhileOptionIsOff() throws Exception {
        writePack("""
                option bool BLOOM = false;
                target sceneTex : RGBA16F;
                pass composite.bloom when(BLOOM) {
                    fragment { sceneTex = texture(sceneTex, screen.uv) * 2.0; }
                }
                """ + FINAL_PASS);
        assertNull(program(load(Map.of()), AvelProgramKind.COMPOSITE, 0));
        assertNotNull(program(load(Map.of("BLOOM", "true")), AvelProgramKind.COMPOSITE, 0));
    }

    @Test
    void targetsOnlyDisabledPassesReadAreNotWritten() throws Exception {
        writePack("""
                option bool REFLECTIONS = false;
                target sceneTex : RGBA16F;
                target normalTex : RGBA16;
                target waterTex : RGBA16F;
                pass gbuffers.terrain blend(waterTex: off) {
                    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }
                    fragment {
                        normalTex = vec4(0.5);
                        sceneTex = vec4(1.0);
                        waterTex = vec4(0.25);
                    }
                }
                pass composite.reflections when(REFLECTIONS) {
                    fragment { sceneTex = texture(sceneTex, screen.uv) + texture(waterTex, screen.uv) * texture(normalTex, screen.uv); }
                }
                """ + FINAL_PASS);
        AvelProgramSource off = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_TERRAIN));
        assertArrayEquals(new int[] {0}, off.directives().drawBuffers());
        assertFalse(off.stage(AvelShaderStage.FRAGMENT).contains("out vec4 avsl_out_waterTex"), off.stage(AvelShaderStage.FRAGMENT));
        assertArrayEquals(new int[] {1, 0, 2}, load(Map.of("REFLECTIONS", "true")).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_TERRAIN)).directives().drawBuffers());
    }

    @Test
    void wholePassBlendCoversTargetsWithoutTheirOwn() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                target dataTex : RGBA16;
                target waterTex : RGBA16F;
                pass gbuffers.water blend(off, waterTex: ONE ONE_MINUS_SRC_ALPHA ONE ONE_MINUS_SRC_ALPHA) {
                    vertex { position = projectionMatrix * modelViewMatrix * vertex.position; }
                    fragment {
                        dataTex = vec4(0.5);
                        waterTex = vec4(0.25);
                    }
                }
                pass composite.mix { fragment { sceneTex = texture(dataTex, screen.uv) + texture(waterTex, screen.uv); } }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        Map<Integer, AvelPassDirectives.Blend> blends = pack.passes().bufferBlends(pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_WATER)).name());
        assertEquals(AvelPassDirectives.Blend.OFF, blends.get(1));
        assertTrue(blends.get(2).isEnabled());
        assertFalse(blends.containsKey(0));
    }

    @Test
    void screenPassWritingOnlyUnreadTargetsIsDropped() throws Exception {
        writePack("""
                option bool HAZE = false;
                target sceneTex : RGBA16F;
                target hazeTex : RGBA16F;
                pass composite.haze { fragment { hazeTex = texture(sceneTex, screen.uv) * 0.5; } }
                pass composite.mix when(HAZE) { fragment { sceneTex = texture(sceneTex, screen.uv) + texture(hazeTex, screen.uv); } }
                """ + FINAL_PASS);
        assertNull(program(load(Map.of()), AvelProgramKind.COMPOSITE, 0));
        assertNotNull(program(load(Map.of("HAZE", "true")), AvelProgramKind.COMPOSITE, 1));
    }

    @Test
    void offBoolOptionIsFalseInsideShaderCode() throws Exception {
        writePack("""
                option bool VIGNETTE = false;
                target sceneTex : RGBA16F;
                pass final {
                    fragment {
                        vec4 color = texture(sceneTex, screen.uv);
                        if (VIGNETTE) color *= 0.5;
                        screen.color = color;
                    }
                }
                """);
        String fragment = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.contains("if (false)"), fragment);
    }

    @Test
    void ifdefInsideBodyFollowsBoolOption() throws Exception {
        writePack("""
                option bool BLOOM = false;
                target sceneTex : RGBA16F;
                pass final {
                    fragment {
                #ifdef BLOOM
                        screen.color = vec4(0.25);
                #else
                        screen.color = texture(sceneTex, screen.uv);
                #endif
                        if (BLOOM) screen.color *= 2.0;
                    }
                }
                """);
        String off = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertFalse(off.contains("vec4(0.25)"), off);
        assertTrue(off.contains("if (false)"), off);
        String on = load(Map.of("BLOOM", "true")).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(on.contains("vec4(0.25)"), on);
        assertTrue(on.contains("if (true)"), on);
    }

    @Test
    void targetWrittenOnlyInAnOffBranchIsNotDrawn() throws Exception {
        writePack("""
                option bool BLUR = false;
                target sceneTex : RGBA16F;
                target bloomTex : RGBA16F;
                target hazeTex : RGBA16F;
                pass composite.bloom {
                    fragment {
                        bloomTex = texture(sceneTex, screen.uv);
                #ifdef BLUR
                        sceneTex = vec4(0.25);
                #endif
                        hazeTex = vec4(0.5);
                    }
                }
                pass composite.mix { fragment { sceneTex = texture(sceneTex, screen.uv) + texture(bloomTex, screen.uv) * texture(hazeTex, screen.uv); } }
                """ + FINAL_PASS);
        AvelProgramSource off = program(load(Map.of()), AvelProgramKind.COMPOSITE, 0);
        assertArrayEquals(new int[] {1, 2}, off.directives().drawBuffers());
        assertTrue(off.stage(AvelShaderStage.FRAGMENT).contains("layout(location = 1) out vec4 avsl_out_hazeTex"), off.stage(AvelShaderStage.FRAGMENT));
        AvelProgramSource on = program(load(Map.of("BLUR", "true")), AvelProgramKind.COMPOSITE, 0);
        assertArrayEquals(new int[] {1, 0, 2}, on.directives().drawBuffers());
        assertTrue(on.stage(AvelShaderStage.FRAGMENT).contains("layout(location = 2) out vec4 avsl_out_hazeTex"), on.stage(AvelShaderStage.FRAGMENT));
    }

    @Test
    void topLevelIfChoosesBetweenDeclarations() throws Exception {
        writePack("""
                option int QUALITY = 1 values(1, 2);
                #if QUALITY >= 2
                const float GAIN = 2.5;
                #else
                const float GAIN = 1.5;
                #endif
                target sceneTex : RGBA16F;
                pass final { fragment { screen.color = texture(sceneTex, screen.uv) * GAIN; } }
                """);
        String low = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(low.contains("GAIN = 1.5") && !low.contains("GAIN = 2.5"), low);
        String high = load(Map.of("QUALITY", "2")).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(high.contains("GAIN = 2.5") && !high.contains("GAIN = 1.5"), high);
    }

    @Test
    void conditionNamingUnknownMacroIsRejected() throws Exception {
        writePack("option bool BLOOM = false;\ntarget sceneTex : RGBA16F;\npass final { fragment {\n#if defined BLOMM || MC_VERSION > 11600\nscreen.color = vec4(1.0);\n#endif\n} }\n");
        String problems = problems();
        assertTrue(problems.contains("pack.avsl:4: BLOMM is not an option"), problems);
        assertFalse(problems.contains("MC_VERSION"), problems);
    }

    @Test
    void blockDirectivesMustBeConditionalAndBalanced() throws Exception {
        writePack("target sceneTex : RGBA16F;\npass final { fragment {\n#define GAIN 2.0\nscreen.color = vec4(1.0);\n} }\npass composite.a { fragment {\n#ifdef AVEL\nsceneTex = vec4(1.0);\n} }\n");
        String problems = problems();
        assertTrue(problems.contains("pack.avsl:3: #define is not allowed inside a block"), problems);
        assertTrue(problems.contains("pack.avsl:7: #ifdef has no #endif in this block"), problems);
    }

    @Test
    void topLevelIfCannotHidePasses() throws Exception {
        writePack("target sceneTex : RGBA16F;\n#ifdef AVEL\n" + FINAL_PASS + "#endif\n");
        assertTrue(problems().contains("pack.avsl:3: pass can't be inside #if"));
    }

    @Test
    void menuLayerConditionOnOptionIsRejected() throws Exception {
        writePack("option bool GLOW = true;\ntarget sceneTex : RGBA16F;\n" + FINAL_PASS + "layer halo {\n#ifdef GLOW\nscreen.color = vec4(1.0);\n#endif\n}\n");
        assertTrue(problems().contains("menu layers follow live option values, so test GLOW with if (GLOW), not #if"));
    }

    @Test
    void dimensionTestedInBlockGetsItsOwnShader() throws Exception {
        writePack("""
                dimension NETHER = "minecraft:the_nether";
                target sceneTex : RGBA16F;
                pass composite.fog {
                    fragment {
                #ifdef NETHER
                        sceneTex = vec4(0.75, 0.0, 0.0, 1.0);
                #else
                        sceneTex = vec4(0.25);
                #endif
                        if (NETHER) sceneTex.a = 0.5;
                    }
                }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        AvelDimension nether = pack.dimensionFor("minecraft:the_nether", null, null);
        assertEquals(new AvelDimension("NETHER"), nether);
        String hot = pack.program(nether, new AvelProgramId(AvelProgramKind.COMPOSITE, 0)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(hot.contains("vec4(0.75, 0.0, 0.0, 1.0)") && hot.contains("if (true)"), hot);
        String plain = pack.program(pack.dimensionFor("minecraft:overworld", null, null), new AvelProgramId(AvelProgramKind.COMPOSITE, 0)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(plain.contains("vec4(0.25)") && plain.contains("if (false)"), plain);
        assertEquals(program(pack, AvelProgramKind.FINAL, 0).stage(AvelShaderStage.FRAGMENT), pack.program(nether, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT));
    }

    @Test
    void dimensionTestedOnlyByDisabledPassStillLoads() throws Exception {
        writePack("""
                option bool FOG = false;
                dimension NETHER = "minecraft:the_nether";
                target sceneTex : RGBA16F;
                pass composite.fog when(FOG) { fragment { sceneTex = NETHER ? vec4(1.0) : vec4(0.0); } }
                """ + FINAL_PASS);
        assertFalse(new AvelDimension("NETHER").equals(load(Map.of()).dimensionFor("minecraft:the_nether", null, null)));
        assertEquals(new AvelDimension("NETHER"), load(Map.of("FOG", "true")).dimensionFor("minecraft:the_nether", null, null));
    }

    @Test
    void dimensionMisuseIsRejected() throws Exception {
        writePack("dimension NETHER = \"minecraft:the_nether\";\ndimension END = \"minecraft:the_end\";\ntarget sceneTex : RGBA16F;\npass composite.fog when(NETHER) { fragment { sceneTex = vec4(1.0); } }\n" + FINAL_PASS);
        String problems = problems();
        assertTrue(problems.contains("pack.avsl:4: when(...) of pass composite.fog names dimension NETHER"), problems);
        assertTrue(problems.contains("pack.avsl:2: dimension END is declared, but no pass tests it"), problems);
    }

    @Test
    void targetTakesTheFirstScaleWhoseConditionHolds() throws Exception {
        writePack("""
                option int VFX = 75 values(100, 75, 50);
                target sceneTex : RGBA16F;
                target vfxTex : RGBA16F scale(0.75, 0.75) when(VFX == 75) scale(0.5, 0.5) when(VFX == 50);
                pass composite.vfx { fragment { vfxTex = vec4(1.0); } }
                pass final { fragment { screen.color = texture(sceneTex, screen.uv) + texture(vfxTex, screen.uv); } }
                """);
        assertEquals("0.75 0.75", load(Map.of()).properties().renderTargets().get("size.buffer.colortex1"));
        assertEquals("0.5 0.5", load(Map.of("VFX", "50")).properties().renderTargets().get("size.buffer.colortex1"));
        assertNull(load(Map.of("VFX", "100")).properties().renderTargets().get("size.buffer.colortex1"));
    }

    @Test
    void fixedTargetSizeStaysInPixels() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                target skyMap : RGBA16F size(192, 108);
                pass composite.sky { fragment { skyMap = vec4(1.0); } }
                pass final { fragment { screen.color = texture(sceneTex, screen.uv) + texture(skyMap, screen.uv); } }
                """);
        assertEquals("192 108", load(Map.of()).properties().renderTargets().get("size.buffer.colortex1"));
    }

    @Test
    void computeImageAccessBindsWritableImage() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                image cloudMap : R8 size(64, 64);
                pass prepare.clouds groups(8, 8, 1) {
                    compute(8, 8) { imageStore(cloudMap, ivec2(compute.id.xy), vec4(1.0)); }
                }
                pass composite.fog {
                    fragment { sceneTex = texture(sceneTex, screen.uv) * texture(cloudMap, screen.uv).r; }
                }
                """ + FINAL_PASS);
        AvelPack pack = load(Map.of());
        AvelProgramSource prepare = pack.computeChain(AvelDimension.ROOT, new AvelProgramId(AvelProgramKind.PREPARE, 0)).stages().get(0);
        BoundResource written = prepare.directives().boundResources().get("cloudMap");
        assertTrue(written.isImage());
        assertArrayEquals(new int[] {8, 8, 1}, prepare.directives().localSize());
        assertEquals("sampler2D", program(pack, AvelProgramKind.COMPOSITE, 0).directives().boundResources().get("cloudMap").type());
    }

    @Test
    void bufferMemberAssignmentMakesPassWriteBuffer() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                buffer exposure size(16) { float average; float target; };
                pass composite.meter {
                    fragment {
                        average = 0.5;
                        sceneTex = texture(sceneTex, screen.uv);
                    }
                }
                pass final { fragment { screen.color = texture(sceneTex, screen.uv) * average; } }
                """);
        AvelPack pack = load(Map.of());
        assertEquals(Map.of("exposure", 0), program(pack, AvelProgramKind.COMPOSITE, 0).directives().storageBuffers());
        assertEquals(Map.of("exposure", 0), pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).directives().storageBuffers());
    }

    @Test
    void rawGlslIsRejectedWithLocation() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                uniform sampler2D colortex0;
                pass final { fragment { screen.color = vec4(gl_FragCoord.xy, 0.0, 1.0); } }
                """);
        String problems = problems();
        assertTrue(problems.contains("pack.avsl:2:"), problems);
        assertTrue(problems.contains("pack.avsl:3: gl_FragCoord"), problems);
    }

    @Test
    void targetWrittenInFunctionIsRejected() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                void paint() { sceneTex = vec4(1.0); }
                pass composite.paint { fragment { paint(); } }
                """ + FINAL_PASS);
        assertTrue(problems().contains("pack.avsl:2: target sceneTex can only be written in a fragment block, not in a function"));
    }

    @Test
    void whenNamingUnknownOptionIsRejected() throws Exception {
        writePack("""
                target sceneTex : RGBA16F;
                pass composite.bloom when(BLOMM) { fragment { sceneTex = vec4(1.0); } }
                """ + FINAL_PASS);
        assertTrue(problems().contains("pack.avsl:2: when(...) of pass composite.bloom names BLOMM, which is not an option"));
    }

    @Test
    void manifestSectionsMoveToSource() throws Exception {
        writePack("target sceneTex : RGBA16F;\n" + FINAL_PASS);
        write("avel.json5", "{ format: 2, source: \"pack.avsl\", targets: { otherTex: {} } }");
        assertTrue(problems().contains("avel.json5: targets belongs in the AvelSL source when format is 2"));
    }

    @Test
    void importedFilesShareDeclarations() throws Exception {
        writePack("import \"lib/color.avsl\";\ntarget sceneTex : RGBA16F;\npass final { fragment { screen.color = grade(texture(sceneTex, screen.uv)); } }\n");
        write("lib/color.avsl", "vec4 grade(vec4 color) { return color * 0.5; }\n");
        assertNotNull(load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)));
    }

    @Test
    void globalVariablesReachOnlyTheStagesThatUseThem() throws Exception {
        writePack("target sceneTex : RGBA16F;\nvec4 tint = vec4(0.5);\nfloat unused[2];\nvoid shade() { tint *= 2.0; }\npass final { fragment { shade(); screen.color = texture(sceneTex, screen.uv) * tint; } }\n");
        String fragment = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stages().get(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.contains("vec4 tint = vec4(0.5);"));
        assertFalse(fragment.contains("unused"));
    }

    @Test
    void libraryCallsBringOnlyTheFunctionsTheyNeed() throws Exception {
        writePack("target sceneTex : RGBA16F;\npass final { fragment { screen.color = vec4(vec3(avel.valueNoise(screen.uv)), 1.0); } }\n");
        String fragment = load(Map.of()).program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stages().get(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.contains("float avel_valueNoise(vec2 p)"));
        assertTrue(fragment.contains("float avel_hash12(vec2 p)"));
        assertFalse(fragment.contains("avel_luminance"));
    }

    @Test
    void unknownLibraryFunctionIsRejected() throws Exception {
        writePack("target sceneTex : RGBA16F;\npass final { fragment { screen.color = vec4(avel.hash21(screen.uv)); } }\n");
        assertTrue(problems().contains("pack.avsl:2: avel.hash21 is not in the Avel library"));
    }

    @Test
    void libraryImportIsRejected() throws Exception {
        writePack("import \"/avel/color.glsl\";\ntarget sceneTex : RGBA16F;\n" + FINAL_PASS);
        assertTrue(problems().contains("pack.avsl:1: the Avel library needs no import"));
    }

    @Test
    void includeDirectiveIsRejected() throws Exception {
        writePack("#include \"/avel/color.glsl\"\ntarget sceneTex : RGBA16F;\n" + FINAL_PASS);
        assertTrue(problems().contains("pack.avsl:1: #include is not used in AvelSL"));
    }

    @Test
    void onlyMenuLayersReadLiveOptionValues() throws Exception {
        writePack("""
                option bool GLOW = true;
                option float GLOW_STRENGTH = 1.0 values(0.5, 1.0);
                float glow() { return GLOW ? GLOW_STRENGTH : 0.0; }
                target sceneTex : RGBA16F;
                pass final { fragment { screen.color = texture(sceneTex, screen.uv) * glow(); } }
                layer halo { screen.color = vec4(glow() * screen.uv.x * hover.GLOW, 0.0, 0.0, 1.0); }
                """);
        AvelPack pack = load(Map.of());
        String layer = pack.menu().layers().get(0).shaderSource();
        assertTrue(layer.contains("uniform float menuOption_GLOW_STRENGTH;"));
        assertTrue(layer.contains("return (menuOption_GLOW > 0.5) ? menuOption_GLOW_STRENGTH : 0.0;"));
        assertTrue(layer.contains("menuHover_GLOW"));
        String world = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stages().get(AvelShaderStage.FRAGMENT);
        assertFalse(world.contains("menuOption_"));
    }

    @Test
    void menuLayerProblemsNameTheLayer() throws Exception {
        writePack("target sceneTex : RGBA16F;\n" + FINAL_PASS + "layer peek blend(glow) pages(LAVA) { screen.color = texture(sceneTex, screen.uv); }\n");
        String problems = problems();
        assertTrue(problems.contains("blend of layer peek must be one of"));
        assertTrue(problems.contains("layer peek names page LAVA, which is not a screen"));
        assertTrue(problems.contains("sceneTex belongs to the world passes and is not available in menu layers"));
    }

    @Test
    void constantDeclaredInTwoFilesIsRejected() throws Exception {
        writePack("import \"a.avsl\";\nconst float SPEED = 1.0;\ntarget sceneTex : RGBA16F;\n" + FINAL_PASS);
        write("a.avsl", "const float SPEED = 2.0;\n");
        assertTrue(problems().contains("SPEED is already declared at a.avsl:1"));
    }
}

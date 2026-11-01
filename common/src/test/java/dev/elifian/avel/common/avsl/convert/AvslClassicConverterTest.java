package dev.elifian.avel.common.avsl.convert;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvslClassicConverterTest {
    private static final String SCREEN_VERTEX = """
            #version 120
            varying vec2 position;
            void main() {
                gl_Position = ftransform();
                position = gl_MultiTexCoord0.xy;
            }
            """;

    @TempDir
    Path classic;

    @TempDir
    Path converted;

    private void write(String path, String text) throws IOException {
        Path file = this.classic.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void writeClassicPack() throws IOException {
        write("shaders.properties", """
                program.composite1.enabled=BLOOM
                uniform.float.dark=0.5
                """);
        write("lib/settings.glsl", """
                #define BLOOM // Bloom
                #define STRENGTH 2 // [1 2 3]
                """);
        write("gbuffers_textured.vsh", """
                #version 120
                #include "/lib/settings.glsl"
                varying vec2 texcoord;
                varying vec4 color;
                void main() {
                    gl_Position = ftransform();
                    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
                    color = gl_Color;
                }
                """);
        write("gbuffers_textured.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                uniform sampler2D texture;
                varying vec2 texcoord;
                varying vec4 color;
                #ifdef BLOOM
                vec3 glow(vec3 c) { return c * float(STRENGTH); }
                #else
                vec3 glow(vec3 c) { return c; }
                #endif
                void main() {
                    vec4 albedo = texture2D(texture, texcoord) * color;
                /* DRAWBUFFERS:02 */
                    gl_FragData[0] = vec4(glow(albedo.rgb), albedo.a);
                    gl_FragData[1] = vec4(1.0);
                }
                """);
        write("composite1.vsh", SCREEN_VERTEX);
        write("composite1.fsh", """
                #version 120
                uniform sampler2D gcolor;
                uniform sampler2D colortex2;
                uniform float viewWidth;
                uniform float dark;
                varying vec2 position;
                void main() {
                    vec3 c = texture2D(gcolor, position).rgb + texture2D(colortex2, position).rgb * 0.1;
                    gl_FragColor = vec4(c * dark, 1.0);
                }
                """);
        write("program/final.glsl", """
                uniform sampler2D colortex0;
                varying vec2 position;
                void main() {
                    vec3 c = texture2D(colortex0, position).rgb;
                #ifdef NETHER
                    c *= vec3(1.0, 0.25, 0.25);
                #endif
                    gl_FragColor = vec4(c, 1.0);
                }
                """);
        write("final.vsh", SCREEN_VERTEX);
        write("final.fsh", "#version 120\n#include \"/program/final.glsl\"\n");
        write("world-1/final.vsh", SCREEN_VERTEX);
        write("world-1/final.fsh", "#version 120\n#define NETHER\n#include \"/program/final.glsl\"\n");
    }

    private AvelPack convertAndLoad(Map<String, String> values) throws Exception {
        AvslClassicConverter.Conversion conversion;
        try (AvelPackSource source = AvelPackLoader.open(this.classic)) {
            conversion = AvslClassicConverter.convert(source, (step, done, total) -> {
            });
        }
        for (Map.Entry<String, byte[]> file : conversion.files().entrySet()) {
            Path target = this.converted.resolve(file.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
        }
        try (AvelPackSource source = AvelPackLoader.open(this.converted)) {
            return AvelPackLoader.load(source, values, null);
        } catch (AvelPackException exception) {
            throw new AssertionError(String.join("\n", exception.problems()) + "\n\n" + Files.readString(this.converted.resolve("pack.avsl")), exception);
        }
    }

    @Test
    void convertedPackLoadsWithItsOptionsAndDrawBuffers() throws Exception {
        writeClassicPack();
        AvelPack pack = convertAndLoad(Map.of());
        assertTrue(pack.isNative());
        assertEquals("true", pack.options().value("BLOOM"));
        assertEquals("2", pack.options().value("STRENGTH"));
        int[] drawBuffers = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_TEXTURED)).directives().drawBuffers();
        assertArrayEquals(new int[] {0, 1}, drawBuffers);
        assertEquals(1, compositePasses(pack));
    }

    @Test
    void optionsStillSwitchBranchesAndPasses() throws Exception {
        writeClassicPack();
        AvelPack pack = convertAndLoad(Map.of("BLOOM", "false"));
        assertEquals(0, compositePasses(pack));
        String fragment = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_TEXTURED)).stage(AvelShaderStage.FRAGMENT);
        assertFalse(fragment.contains("STRENGTH"));
    }

    @Test
    void programsDisabledInsidePropertyConditionsRunOutsideThem() throws Exception {
        writeClassicPack();
        write("shaders.properties", """
                screen = BLOOM STRENGTH
                #if STRENGTH > 1
                program.composite1.enabled = false
                #endif
                """);
        assertEquals(1, compositePasses(convertAndLoad(Map.of("STRENGTH", "1"))));
        assertEquals(0, compositePasses(convertAndLoad(Map.of("STRENGTH", "3"))));
    }

    @Test
    void packTemporalAntialiasingStartsOffForAvelsUpscaler() throws Exception {
        writeClassicPack();
        write("shaders.properties", """
                screen = BLOOM ENABLE_TAA
                """);
        write("lang/en_us.lang", "value.ENABLE_TAA.0=Off\n");
        write("composite1.fsh", """
                #version 120
                #define ENABLE_TAA 1 // [0 1]
                void main() {
                #if ENABLE_TAA == 1
                    gl_FragColor = vec4(0.25);
                #else
                    gl_FragColor = vec4(0.75);
                #endif
                }
                """);
        String byDefault = compositeFragment(convertAndLoad(Map.of()));
        assertTrue(byDefault.contains("vec4(0.75)") && !byDefault.contains("vec4(0.25)"), byDefault);
        assertTrue(compositeFragment(convertAndLoad(Map.of("ENABLE_TAA", "1"))).contains("vec4(0.25)"));
    }

    @Test
    void dimensionFoldersBecomeDimensionBranches() throws Exception {
        writeClassicPack();
        AvelPack pack = convertAndLoad(Map.of());
        AvelDimension nether = pack.dimensionFor("minecraft:the_nether");
        String netherFinal = pack.program(nether, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        String rootFinal = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(netherFinal.contains("final_dim_nether_fsh();"));
        assertFalse(netherFinal.contains("final_fsh();"));
        assertTrue(rootFinal.contains("final_fsh();"));
        assertFalse(rootFinal.contains("final_dim_nether_fsh();"));
    }

    @Test
    void stageTexturesReplaceTheirSamplersAndGlobalsSeeInputs() throws Exception {
        writeClassicPack();
        write("shaders.properties", """
                program.composite1.enabled=BLOOM
                uniform.float.dark=0.5
                texture.composite.gaux1=tex/dirt.png
                """);
        write("tex/dirt.png", "");
        write("composite1.fsh", """
                #version 120
                uniform sampler2D colortex4;
                varying vec2 position;
                float shade = position.x;
                void main() {
                    gl_FragColor = vec4(texture2D(colortex4, position).rgb * shade, 1.0);
                }
                """);
        String fragment = compositeFragment(convertAndLoad(Map.of()));
        assertTrue(fragment.contains("composite_gaux1"), fragment);
        assertFalse(fragment.contains("ctex4"));
        int main = fragment.indexOf("void composite1_fsh()");
        assertTrue(main >= 0 && fragment.indexOf("shade = ") > main, fragment);
    }

    @Test
    void varyingNamedLikeACustomUniformStaysTheProgramsOwn() throws Exception {
        writeClassicPack();
        write("composite1.vsh", """
                #version 120
                varying vec2 position;
                varying float dark;
                void main() {
                    gl_Position = ftransform();
                    position = gl_MultiTexCoord0.xy;
                    dark = 0.25;
                }
                """);
        write("composite1.fsh", """
                #version 120
                uniform sampler2D gcolor;
                varying vec2 position;
                varying float dark;
                void main() {
                    gl_FragColor = vec4(texture2D(gcolor, position).rgb * dark, 1.0);
                }
                """);
        String fragment = compositeFragment(convertAndLoad(Map.of()));
        assertTrue(fragment.contains("dark_"), fragment);
    }

    @Test
    void unknownUniformGoesToRawUnlessAnotherProgramDeclaresTheNameAsVarying() throws Exception {
        writeClassicPack();
        write("composite1.fsh", """
                #version 120
                uniform sampler2D gcolor;
                uniform vec4 lightCol;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(gcolor, position) * lightCol;
                }
                """);
        assertTrue(compositeFragment(convertAndLoad(Map.of())).contains("uniform vec4 lightCol;"));
        write("final.vsh", """
                #version 120
                varying vec2 position;
                varying vec4 lightCol;
                void main() {
                    gl_Position = ftransform();
                    position = gl_MultiTexCoord0.xy;
                    lightCol = vec4(1.0);
                }
                """);
        write("final.fsh", """
                #version 120
                uniform sampler2D colortex0;
                varying vec2 position;
                varying vec4 lightCol;
                void main() {
                    gl_FragColor = texture2D(colortex0, position) * lightCol;
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String finalFragment = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(compositeFragment(pack).contains("uniform vec4 lightCol;"), compositeFragment(pack));
        assertTrue(finalFragment.contains("lightCol_final"), finalFragment);
    }

    @Test
    void unknownUniformsOfDifferentTypesDoNotShareOneDeclaration() throws Exception {
        writeClassicPack();
        write("composite1.fsh", """
                #version 120
                uniform sampler2D gcolor;
                uniform float strength;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(gcolor, position) * strength;
                }
                """);
        write("final.fsh", """
                #version 120
                uniform sampler2D colortex0;
                uniform vec2 strength;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(colortex0, position + strength);
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String finalFragment = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(compositeFragment(pack).contains("uniform float strength;"), compositeFragment(pack));
        assertTrue(finalFragment.contains("strength_final"), finalFragment);
        assertFalse(finalFragment.contains("uniform vec2 strength;"), finalFragment);
    }

    @Test
    void unknownUniformNamedLikeAFunctionIsRenamed() throws Exception {
        writeClassicPack();
        write("composite1.fsh", """
                #version 120
                uniform sampler2D gcolor;
                varying vec2 position;
                float shade(float v) {
                    return v * 0.5;
                }
                void main() {
                    gl_FragColor = texture2D(gcolor, position) * shade(1.0);
                }
                """);
        write("final.fsh", """
                #version 120
                uniform sampler2D colortex0;
                uniform float shade;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(colortex0, position) * shade;
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String finalFragment = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertFalse(finalFragment.contains("uniform float shade;"), finalFragment);
        assertTrue(finalFragment.contains("shade_final"), finalFragment);
    }

    @Test
    void globalShadowingABuiltInUniformStaysInItsProgram() throws Exception {
        writeClassicPack();
        write("lib/view.glsl", """
                vec3 toView(vec2 p) {
                    return (gbufferProjectionInverse * vec4(p, 0.0, 1.0)).xyz;
                }
                """);
        write("composite1.fsh", """
                #version 120
                uniform mat4 gbufferModelView;
                varying vec2 position;
                mat4 gbufferProjectionInverse = gbufferModelView;
                #include "/lib/view.glsl"
                void main() {
                    gl_FragColor = vec4(toView(position), 1.0);
                }
                """);
        write("final.fsh", """
                #version 120
                uniform mat4 gbufferProjectionInverse;
                varying vec2 position;
                #include "/lib/view.glsl"
                void main() {
                    gl_FragColor = vec4(toView(position), 1.0);
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String finalFragment = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertFalse(finalFragment.contains("avel_pack_gbufferProjectionInverse"), finalFragment);
        assertTrue(compositeFragment(pack).contains("gbufferProjectionInverse_"), compositeFragment(pack));
    }

    @Test
    void vertexAndFragmentKeepTheirOwnVersionOfAFunction() throws Exception {
        writeClassicPack();
        write("composite1.vsh", """
                #version 120
                varying vec2 position;
                vec4 toClip(vec3 p) {
                    return vec4(p, 1.0);
                }
                void main() {
                    gl_Position = toClip(ftransform().xyz);
                    position = gl_MultiTexCoord0.xy;
                }
                """);
        write("composite1.fsh", """
                #version 120
                varying vec2 position;
                vec3 toClip(vec3 p) {
                    return p * 0.5;
                }
                void main() {
                    gl_FragColor = vec4(toClip(vec3(position, 0.0)), 1.0);
                }
                """);
        String fragment = compositeFragment(convertAndLoad(Map.of()));
        assertTrue(fragment.contains("p * 0.5"), fragment);
        assertFalse(fragment.contains("vec4(p, 1.0)"), fragment);
    }

    @Test
    void intArgumentsBesideFloatsBecomeFloats() throws Exception {
        writeClassicPack();
        write("composite1.fsh", """
                #version 120
                uniform sampler2D gcolor;
                varying vec2 position;
                int steps = 4;
                void main() {
                    int clamped = clamp(steps, 0, 8);
                    float light = clamp(texture2D(gcolor, position).r * 8.0, 0.0, steps) + max(0.5, 1);
                    gl_FragColor = vec4(light / float(clamped));
                }
                """);
        String fragment = compositeFragment(convertAndLoad(Map.of()));
        assertTrue(fragment.contains("0.0, float(steps))"), fragment);
        assertTrue(fragment.contains("max(0.5, 1.0)"), fragment);
        assertTrue(fragment.contains("clamp(steps, 0, 8)"), fragment);
    }

    @Test
    void sharedFilesBecomeModulesAndBodyDefinesStillSwitch() throws Exception {
        writeClassicPack();
        write("lib/tint.glsl", """
                struct Glow { float strength; } glow;
                float fade = 1.0
                #if STRENGTH == 3
                    * 0.5
                #endif
                ;
                vec3 tint(vec3 c) {
                    #if STRENGTH == 3
                        #define TINT 2.0
                    #else
                        #define TINT 1.0
                    #endif
                    return c * TINT * fade * glow.strength;
                }
                """);
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                #include "/lib/tint.glsl"
                uniform sampler2D gcolor;
                varying vec2 position;
                void main() {
                    gl_FragColor = vec4(tint(texture2D(gcolor, position).rgb), 1.0);
                }
                """);
        String fragment = compositeFragment(convertAndLoad(Map.of()));
        assertFalse(fragment.contains("2.0") || fragment.contains("0.5"), fragment);
        String strong = compositeFragment(convertAndLoad(Map.of("STRENGTH", "3")));
        assertTrue(strong.contains("2.0") && strong.contains("0.5"), strong);
        assertTrue(Files.readString(this.converted.resolve("pack.avsl")).contains("import \"avsl/lib/tint.avsl\";"));
        assertTrue(Files.readString(this.converted.resolve("avsl/lib/tint.avsl")).contains("vec3 tint("));
        assertTrue(Files.readString(this.converted.resolve("avsl/composite1.avsl")).contains("void composite1_fsh()"));
    }

    @Test
    void bodyDefinesDoNotRenameOtherFunctionsParameters() throws Exception {
        writeClassicPack();
        write("lib/shade.glsl", """
                vec3 shade(vec3 c, float depth) {
                    return c * depth;
                }
                """);
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                #include "/lib/shade.glsl"
                uniform sampler2D gcolor;
                varying vec2 position;
                void main() {
                #if STRENGTH == 3
                    float depth = 0.5;
                #else
                    #define depth 0.25
                #endif
                    gl_FragColor = vec4(shade(texture2D(gcolor, position).rgb, depth), 1.0);
                }
                """);
        for (String strength : List.of("1", "3")) {
            String fragment = compositeFragment(convertAndLoad(Map.of("STRENGTH", strength)));
            assertFalse(fragment.lines().anyMatch(line -> line.matches("#\\s*define\\s+depth\\b.*")), fragment);
            assertTrue(fragment.contains("float depth)") && fragment.contains("0.25") == strength.equals("1"), fragment);
        }
    }

    @Test
    void unplacedTogglesFollowTheirConditionsAndImagesKeepTheirNames() throws Exception {
        writeClassicPack();
        write("shaders.properties", "screen=STRENGTH BLOOM\n");
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                #if STRENGTH == 3
                    #define STRONG
                #endif
                uniform writeonly image2D atlas_img;
                uniform sampler2D gcolor;
                varying vec2 position;
                void main() {
                    vec3 color = texture2D(gcolor, position).rgb;
                    #ifdef STRONG
                        color *= 2.0;
                    #endif
                    imageStore(atlas_img, ivec2(0), vec4(color, 1.0));
                    gl_FragColor = vec4(color, 1.0);
                }
                """);
        assertFalse(compositeFragment(convertAndLoad(Map.of())).contains("2.0"));
        assertTrue(compositeFragment(convertAndLoad(Map.of("STRENGTH", "3"))).contains("2.0"));
        assertTrue(Files.readString(this.converted.resolve("pack.avsl")).contains("uniform writeonly image2D atlas_img;"));
    }

    @Test
    void includeGuardsUnderOptionsDoNotHideLaterIncludes() throws Exception {
        writeClassicPack();
        write("lib/glow.glsl", """
                #ifndef INCLUDE_GLOW
                #define INCLUDE_GLOW
                vec3 glow(vec3 c) { return c * 4.0; }
                #endif
                """);
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                #if STRENGTH > 1
                    #include "/lib/glow.glsl"
                #endif
                #if STRENGTH == 1
                    #include "/lib/glow.glsl"
                #endif
                uniform sampler2D gcolor;
                varying vec2 position;
                void main() {
                    gl_FragColor = vec4(glow(texture2D(gcolor, position).rgb), 1.0);
                }
                """);
        for (String strength : List.of("1", "2", "3")) {
            assertTrue(compositeFragment(convertAndLoad(Map.of("STRENGTH", strength))).contains("c * 4.0"), strength);
        }
        assertFalse(Files.readString(this.converted.resolve("avsl/lib/glow.avsl")).contains("INCLUDE_GLOW"));
    }

    @Test
    void hardwareFilteredShadowsKeepRawDepthReads() throws Exception {
        writeClassicPack();
        write("gbuffers_textured.fsh", """
                #version 120
                uniform sampler2DShadow shadowtex0;
                varying vec2 texcoord;
                void main() {
                    gl_FragData[0] = shadow2D(shadowtex0, vec3(texcoord, 0.5));
                }
                """);
        write("composite1.fsh", """
                #version 120
                const bool shadowHardwareFiltering = true;
                uniform sampler2D shadowtex0;
                varying vec2 position;
                void main() {
                    gl_FragColor = vec4(texelFetch(shadowtex0, ivec2(position), 0).x);
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String composite = compositeFragment(pack);
        assertTrue(composite.contains("uniform sampler2D shadowtex0;") && composite.contains("texelFetch(shadowtex0,"), composite);
        String textured = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_TEXTURED)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(textured.contains("uniform sampler2DShadow shadowtex0HW;"), textured);
    }

    @Test
    void hardwareFilteringOfOneShadowTextureComparesThroughIt() throws Exception {
        writeClassicPack();
        write("gbuffers_textured.fsh", """
                #version 120
                const bool shadowHardwareFiltering1 = true;
                uniform sampler2DShadow shadowtex1;
                varying vec2 texcoord;
                void main() {
                    gl_FragData[0] = vec4(texture(shadowtex1, vec3(texcoord, 0.5)));
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String textured = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.GBUFFERS_TEXTURED)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(textured.contains("texture(shadowtex1HW, vec3("), textured);
    }

    @Test
    void stageTextureReplacesOnlySamplersOfItsDimensions() throws Exception {
        writeClassicPack();
        write("shaders.properties", """
                texture.composite.colortex0.1 = image/fog.dat TEXTURE_3D R8 2 2 2 RED UNSIGNED_BYTE
                """);
        Files.createDirectories(this.classic.resolve("shaders/image"));
        Files.write(this.classic.resolve("shaders/image/fog.dat"), new byte[8]);
        write("composite1.fsh", """
                #version 120
                uniform sampler3D colortex0;
                varying vec2 position;
                void main() {
                    gl_FragColor = vec4(texture3D(colortex0, vec3(position, 0.5)).r);
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        assertTrue(compositeFragment(pack).contains("texture(composite_colortex0,"), compositeFragment(pack));
        String last = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.FINAL)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(last.contains("texture(ctex0,") && !last.contains("composite_colortex0"), last);
    }

    @Test
    void stageTextureStopsReplacingAColorBufferOnceAnEarlierPassWritesIt() throws Exception {
        writeClassicPack();
        write("shaders.properties", "texture.composite.colortex6=tex/noise.png\n");
        write("tex/noise.png", "");
        write("composite.vsh", SCREEN_VERTEX);
        write("composite.fsh", """
                #version 120
                uniform sampler2D colortex6;
                varying vec2 position;
                void main() {
                /* DRAWBUFFERS:6 */
                    gl_FragData[0] = texture2D(colortex6, position);
                }
                """);
        write("composite2.vsh", SCREEN_VERTEX);
        write("composite2.fsh", """
                #version 120
                uniform sampler2D colortex6;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(colortex6, position);
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        String writer = pack.program(AvelDimension.ROOT, AvelProgramId.of(AvelProgramKind.COMPOSITE)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(writer.contains("texture(composite_colortex6,"), writer);
        String reader = pack.program(AvelDimension.ROOT, new AvelProgramId(AvelProgramKind.COMPOSITE, 2)).stage(AvelShaderStage.FRAGMENT);
        assertTrue(reader.contains("texture(ctex6,") && !reader.contains("composite_colortex6"), reader);
    }

    @Test
    void optionNamingASamplerOrMacroKeepsItsDefault() throws Exception {
        writeClassicPack();
        write("lib/settings.glsl", """
                #define BLOOM // Bloom
                #define STRENGTH 2 // [1 2 3]
                #define GLOW_NEVER 1
                #define GLOW_ALWAYS 2
                #define GLOW GLOW_NEVER // [GLOW_NEVER GLOW_ALWAYS]
                #define DEBUG_SAMPLER colortex2 // [colortex2 colortex3]
                """);
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                uniform sampler2D DEBUG_SAMPLER;
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(DEBUG_SAMPLER, position);
                #if GLOW == GLOW_ALWAYS
                    gl_FragColor *= 2.0;
                #endif
                }
                """);
        AvelPack pack = convertAndLoad(Map.of());
        assertTrue(Files.readString(this.converted.resolve("pack.avsl")).contains("#define GLOW_NEVER 1\n#define GLOW GLOW_NEVER"));
        String composite = compositeFragment(pack);
        assertTrue(composite.contains("texture(ctex2,") && !composite.contains("DEBUG_SAMPLER"), composite);
    }

    @Test
    void functionReturningAnArrayStaysAFunction() throws Exception {
        writeClassicPack();
        write("composite1.fsh", """
                #version 120
                varying vec2 position;
                float[2] weights(float x) { return float[2](x, 1.0 - x); }
                void main() {
                    float w[2] = weights(position.x);
                    gl_FragColor = vec4(w[0], w[1], 0.0, 1.0);
                }
                """);
        String composite = compositeFragment(convertAndLoad(Map.of()));
        assertTrue(composite.contains("float[2] weights(float x)"), composite);
    }

    @Test
    void macrosNamingSamplersUseTheTargets() throws Exception {
        writeClassicPack();
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                uniform sampler2D colortex0;
                uniform sampler2D colortex1;
                #if STRENGTH > 1
                    #define SOURCE colortex1
                #else
                    #define SOURCE colortex0
                #endif
                varying vec2 position;
                void main() {
                    gl_FragColor = texture2D(SOURCE, position);
                }
                """);
        convertAndLoad(Map.of());
        String defines;
        try (Stream<Path> files = Files.walk(this.converted)) {
            defines = files.filter(file -> file.toString().endsWith(".avsl")).map(file -> {
                try {
                    return Files.readString(file);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }).flatMap(String::lines).filter(line -> line.startsWith("#define SOURCE")).collect(Collectors.joining("\n"));
        }
        assertEquals("#define SOURCE ctex1\n#define SOURCE ctex0", defines);
    }

    @Test
    void optionsDefinedUnderConditionsStayOffOutsideThem() throws Exception {
        writeClassicPack();
        write("shaders.properties", """
                screen = BLOOM STRENGTH SHINE
                """);
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                #if STRENGTH > 1
                    #define SHINE // Shine
                #endif
                void main() {
                #ifdef SHINE
                    gl_FragColor = vec4(0.25);
                #else
                    gl_FragColor = vec4(0.75);
                #endif
                }
                """);
        assertTrue(compositeFragment(convertAndLoad(Map.of("STRENGTH", "1"))).contains("vec4(0.75)"));
        String strong = compositeFragment(convertAndLoad(Map.of("STRENGTH", "3")));
        assertTrue(strong.contains("vec4(0.25)") && !strong.contains("vec4(0.75)"), strong);
    }

    @Test
    void optionsUndefinedUnderConditionsStayOffInsideThem() throws Exception {
        writeClassicPack();
        write("shaders.properties", """
                screen = BLOOM STRENGTH SHINE
                """);
        write("composite1.fsh", """
                #version 120
                #include "/lib/settings.glsl"
                #define SHINE // Shine
                #if STRENGTH > 1
                #else
                    #undef SHINE
                #endif
                void main() {
                #ifdef SHINE
                    gl_FragColor = vec4(0.25);
                #else
                    gl_FragColor = vec4(0.75);
                #endif
                }
                """);
        String weak = compositeFragment(convertAndLoad(Map.of("STRENGTH", "1")));
        assertTrue(weak.contains("vec4(0.75)") && !weak.contains("vec4(0.25)"), weak);
        assertTrue(compositeFragment(convertAndLoad(Map.of("STRENGTH", "3"))).contains("vec4(0.25)"));
    }

    private static String compositeFragment(AvelPack pack) {
        AvelProgramId composite = pack.programs().get(AvelDimension.ROOT).keySet().stream().filter(id -> id.kind() == AvelProgramKind.COMPOSITE).findFirst().orElseThrow();
        return pack.program(AvelDimension.ROOT, composite).stage(AvelShaderStage.FRAGMENT);
    }

    private static int compositePasses(AvelPack pack) {
        int count = 0;
        for (AvelProgramId id : pack.programs().get(AvelDimension.ROOT).keySet()) {
            if (id.kind() == AvelProgramKind.COMPOSITE) count++;
        }
        return count;
    }
}

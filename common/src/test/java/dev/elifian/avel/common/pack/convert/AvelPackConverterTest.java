package dev.elifian.avel.common.pack.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelPackConverterTest {
    /** An Iris option that is off by default; written as a format argument, since the build reads a line starting with it as a directive. */
    private static final String DISABLED = "//#define";
    private static final String VERTEX = """
            #version 120
            varying vec2 texCoord;
            void main() {
                texCoord = gl_MultiTexCoord0.xy;
                gl_Position = ftransform();
            }
            """;
    private static final String FRAGMENT = """
            #version 120
            varying vec2 texCoord;
            uniform sampler2D texture;
            void main() {
                gl_FragData[0] = texture2D(texture, texCoord);
            }
            """;
    private static final String FULLSCREEN_VERTEX = """
            #version 120
            varying vec2 texCoord;
            void main() {
                texCoord = gl_MultiTexCoord0.xy;
                gl_Position = ftransform();
            }
            """;

    @TempDir
    Path root;

    private void write(String path, String text) throws IOException {
        Path file = this.root.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void terrain(String fragment) throws IOException {
        this.write("gbuffers_terrain.vsh", VERTEX);
        this.write("gbuffers_terrain.fsh", fragment);
    }

    private AvelPackConverter.Conversion convert() throws Exception {
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            return AvelPackConverter.convert(source, AvelTestPrelude.BIOMES, (step, done, total) -> {
            });
        }
    }

    private static String file(AvelPackConverter.Conversion conversion, String path) {
        byte[] bytes = conversion.files().get(path);
        assertTrue(bytes != null, path + " is missing; problems: " + conversion.report().problems());
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void assertConverted(AvelPackConverter.Conversion conversion) {
        assertEquals(List.of(), conversion.report().leftOut(), String.join("\n", conversion.report().problems()));
    }

    @Test
    void optionBlockEndingInIfKeepsItsDeclarations() throws Exception {
        this.terrain("""
                #version 120
                %s MATERIALS
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    if (albedo.a > 0.5) {
                        #ifdef MATERIALS
                        float ao = albedo.g;
                        if (ao > 0.5)
                            albedo.r = 1.0;
                        #endif
                        #ifdef MATERIALS
                        albedo.rgb *= ao;
                        #endif
                    }
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("float ao;"), pass);
        assertTrue(pass.contains("albedo.rgb *= ao;"), pass);
        assertFalse(conversion.report().notes().stream().anyMatch(note -> note.contains("kept the branch of the default options")), String.join("\n", conversion.report().notes()));
    }

    @Test
    void braceOpenedInOneBranchAndClosedByAnotherConditionalConverts() throws Exception {
        this.terrain("""
                #version 120
                #define STYLE 2 //[1 2]
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #if STYLE >= 2
                        albedo.r = 1.0;
                    #else
                        if (albedo.a > 0.5) {
                            albedo.g = 1.0;
                    #endif
                    albedo.b = 0.5;
                    #if STYLE == 1
                        }
                    #endif
                    gl_FragData[0] = albedo;
                }
                """);
        this.write("shaders.properties", "screen = STYLE\n");
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("albedo.r = 1.0;") && pass.contains("albedo.g = 1.0;"), pass + String.join("\n", conversion.report().notes()));
        assertFalse(conversion.report().notes().stream().anyMatch(note -> note.contains("kept the branch of the default options")), String.join("\n", conversion.report().notes()));
    }

    @Test
    void elseThatEndsAnOptionBranchJoinsTheChainOfTheNextOption() throws Exception {
        this.terrain("""
                #version 120
                #define GBUFFERS_TERRAIN
                %s SWAY
                #define LEAVES
                %s LAVA
                #define LILY
                #define WATER
                #if defined SWAY || defined LEAVES || defined LAVA || defined LILY
                    #define ANY_TERRAIN
                #endif
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    int mat = int(albedo.a * 255.0);
                    #ifdef GBUFFERS_TERRAIN
                        #ifdef SWAY
                            if (mat == 1) {
                                albedo.r = 1.0;
                            }
                            #if defined LEAVES || defined LAVA || defined LILY
                                else
                            #endif
                        #endif
                        #ifdef LEAVES
                            if (mat == 2) {
                                albedo.g = 1.0;
                            }
                            #ifdef NETHER
                                else if (mat == 5) {
                                    albedo.g = 0.5;
                                }
                            #endif
                            #if defined LAVA || defined LILY
                                else
                            #endif
                        #endif
                        #ifdef LAVA
                            if (mat == 3) {
                                albedo.b = 1.0;
                            }
                            #ifdef LILY
                                else
                            #endif
                        #endif
                        #ifdef LILY
                            if (mat == 4) {
                                albedo.b = 0.5;
                            }
                        #endif
                    #endif
                    #ifdef GBUFFERS_TERRAIN
                        #ifdef WATER
                            #ifdef ANY_TERRAIN
                                else
                            #endif
                            if (mat == 6) {
                                albedo.a = 0.5;
                            }
                        #endif
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED, DISABLED));
        this.write("shaders.properties", "screen = SWAY LEAVES LAVA LILY WATER\n");
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("albedo.r = 1.0;") && pass.contains("albedo.g = 1.0;") && pass.contains("albedo.b = 1.0;") && pass.contains("albedo.b = 0.5;") && pass.contains("albedo.a = 0.5;"), pass);
        assertFalse(conversion.report().notes().stream().anyMatch(note -> note.contains("kept the branch of the default options")), pass + String.join("\n", conversion.report().notes()));
    }

    @Test
    void argumentChainCoveringEveryOptionValueKeepsTheArgument() throws Exception {
        this.terrain("""
                #version 120
                #define SIZE 1 //[1 2 3]
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    vec3 scale = vec3(1.0,
                    #if SIZE == 1
                        2.0,
                    #elif SIZE == 2
                        3.0,
                    #elif SIZE == 3
                        4.0,
                    #endif
                        1.0);
                    gl_FragData[0] = vec4(albedo.rgb * scale, albedo.a);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(file(conversion, "passes/gbuffers_terrain.avsl").contains("4.0"));
    }

    @Test
    void optionBranchReadingAnUndeclaredNameIsLeftOut() throws Exception {
        this.terrain("""
                #version 120
                %s SNOWY
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef SNOWY
                        albedo.rgb /= glColor.rgb;
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("glColor"));
        assertTrue(conversion.report().notes().stream().anyMatch(note -> note.contains("glColor")), String.join("\n", conversion.report().notes()));
    }

    @Test
    void optionGlobalReadingAnUndeclaredNameIsLeftOutWithItsReaders() throws Exception {
        this.terrain("""
                #version 120
                %s NIGHT_TINT
                varying vec2 texCoord;
                uniform sampler2D texture;
                #ifdef NIGHT_TINT
                    vec3 tint = nightSkyColor * 0.5;
                    vec3 tinted(vec3 color) { return color * tint; }
                #endif
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef NIGHT_TINT
                        albedo.rgb = tinted(albedo.rgb);
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("nightSkyColor"));
        assertTrue(conversion.report().notes().stream().anyMatch(note -> note.contains("nightSkyColor")), String.join("\n", conversion.report().notes()));
    }

    @Test
    void programTheDefaultsRunIsReportedAsMissingWhenLeftOut() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord) * undeclaredTint;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertEquals(List.of("gbuffers_terrain"), conversion.report().missing());
        assertTrue(file(conversion, "CONVERSION.md").contains("draws differently from the original: gbuffers_terrain"));
    }

    @Test
    void uniformReadingABiomeTheGameLacksReadsZero() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                uniform float inPaleGarden;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    albedo.r *= 1.0 - inPaleGarden;
                    gl_FragData[0] = albedo;
                }
                """);
        this.write("shaders.properties", "uniform.float.inPaleGarden = if(biome == BIOME_PALE_GARDEN, 1, 0)\n");
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String resources = conversion.files().containsKey("resources.avsl") ? file(conversion, "resources.avsl") : "";
        assertFalse(resources.contains("BIOME_PALE_GARDEN"), resources);
    }

    @Test
    void propertiesOfOtherOptionValuesAreDeclaredUnderTheirConditions() throws Exception {
        this.terrain("""
                #version 120
                #define RES 0.5 //[0.5 1.0]
                %s SHINE
                varying vec2 texCoord;
                uniform sampler2D texture;
                #ifdef SHINE
                uniform sampler2D shineTex;
                uniform float shineLevel;
                #endif
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef SHINE
                    albedo.rgb += texture2D(shineTex, texCoord).rgb * shineLevel;
                    #endif
                    /* DRAWBUFFERS:01 */
                    gl_FragData[0] = albedo;
                    gl_FragData[1] = albedo;
                }
                """.formatted(DISABLED));
        this.write("textures/shine.png", "");
        this.write("shaders.properties", """
                screen = RES SHINE
                size.buffer.colortex1 = RES RES
                #ifdef SHINE
                    customTexture.shineTex = textures/shine.png
                    uniform.float.shineLevel = frameTimeCounter * 0.5
                #endif
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        StringBuilder sources = new StringBuilder();
        for (Map.Entry<String, byte[]> converted : conversion.files().entrySet()) {
            if (converted.getKey().endsWith(".avsl")) sources.append(new String(converted.getValue(), StandardCharsets.UTF_8));
        }
        assertTrue(sources.indexOf("texture shineTex = \"textures/shine.png\"") >= 0, sources::toString);
        assertTrue(sources.indexOf("shineLevel = frameTimeCounter * 0.5") >= 0, sources::toString);
        assertTrue(sources.indexOf("scale(1.0, 1.0) when(RES == 1.0) scale(0.5, 0.5) when(RES == 0.5)") >= 0, sources::toString);
    }

    @Test
    void cloudsAreDeclaredAfterThePassesDrawnBeforeThem() throws Exception {
        this.write("gbuffers_clouds.vsh", VERTEX);
        this.write("gbuffers_clouds.fsh", FRAGMENT);
        this.write("gbuffers_entities.vsh", VERTEX);
        this.write("gbuffers_entities.fsh", FRAGMENT);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pack = file(conversion, "pack.avsl");
        assertTrue(pack.indexOf("gbuffers_entities") < pack.indexOf("gbuffers_clouds"), pack);
    }

    @Test
    void translucentPassesAreDeclaredAfterDeferredWhereIrisDrawsThem() throws Exception {
        this.write("gbuffers_water.vsh", VERTEX);
        this.write("gbuffers_water.fsh", FRAGMENT);
        this.write("gbuffers_hand.vsh", VERTEX);
        this.write("gbuffers_hand.fsh", FRAGMENT);
        this.write("deferred.vsh", VERTEX);
        this.write("deferred.fsh", FRAGMENT);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pack = file(conversion, "pack.avsl");
        assertTrue(pack.indexOf("passes/gbuffers_hand") < pack.indexOf("passes/deferred"), pack);
        assertTrue(pack.indexOf("passes/deferred") < pack.indexOf("passes/gbuffers_water"), pack);
    }

    @Test
    void fixedFunctionAlphaTestOfCompatibilityShadersDiscardsOnOutputZero() throws Exception {
        this.write("shaders.properties", "alphaTest.gbuffers_water = GREATER 0.5\n");
        this.write("shadow.vsh", VERTEX);
        this.write("shadow.fsh", """
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord);
                    if (texCoord.x > 0.5) return;
                    gl_FragData[0].rgb *= 0.5;
                }
                """);
        this.write("gbuffers_water.vsh", VERTEX);
        this.write("gbuffers_water.fsh", FRAGMENT);
        this.terrain("""
                #version 330 core
                in vec2 texCoord;
                uniform sampler2D gtexture;
                layout(location = 0) out vec4 color;
                void main() {
                    color = texture(gtexture, texCoord);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String hostTest = "if (fragment.alphaTested && !(shadowcolor0.a > alphaTestRef))";
        String shadow = file(conversion, "passes/shadow.avsl");
        assertTrue(shadow.indexOf(hostTest) < shadow.indexOf("return;") && shadow.lastIndexOf(hostTest) > shadow.indexOf("return;"), shadow);
        assertTrue(file(conversion, "passes/gbuffers_water.avsl").contains("if (!(colortex0.a > 0.5))"), file(conversion, "passes/gbuffers_water.avsl"));
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("alphaTested"), file(conversion, "passes/gbuffers_terrain.avsl"));
    }

    @Test
    void declarationOnlyTheOtherOptionMakesInAnInnerBlockKeepsTheOuterValue() throws Exception {
        this.terrain("""
                #version 120
                #define GLASS
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 color = texture2D(texture, texCoord);
                    #ifdef GLASS
                        vec2 offset = texCoord - 0.5;
                    #endif
                    if (color.a > 0.5) {
                        #ifndef GLASS
                            vec2 offset = texCoord;
                        #endif
                        color.rg += offset;
                    }
                    gl_FragData[0] = color;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String terrain = file(conversion, "passes/gbuffers_terrain.avsl");
        assertEquals(terrain.indexOf("vec2 offset"), terrain.lastIndexOf("vec2 offset"), terrain);
    }

    @Test
    void convertingAgainReplacesAnOlderConversion() throws Exception {
        this.terrain(FRAGMENT);
        Path output = this.root.resolveSibling(this.root.getFileName() + " AVSL");
        Files.createDirectories(output.resolve("avsl"));
        Files.writeString(output.resolve("CONVERSION.md"), "# Conversion of pack\n\nAvel converted this pack from classic shaders to AvelSL.\n");
        Files.writeString(output.resolve("avsl/pack.avsl"), "stale");
        assertTrue(AvelPackConverter.isOutdated(output));
        AvelPackConverter.convert(this.root, output, AvelTestPrelude.BIOMES, (step, done, total) -> {
        });
        assertFalse(AvelPackConverter.isOutdated(output));
        assertFalse(Files.exists(output.resolve("avsl")));
        assertTrue(Files.exists(output.resolve("pack.avsl")));
    }

    @Test
    void switchWithCasesUnderOptionConverts() throws Exception {
        this.terrain("""
                #version 120
                %s EXTRA_MODE
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    int mode = int(albedo.a * 3.0);
                    switch (mode) {
                    case 0:
                        albedo.r = 0.0;
                        break;
                    #ifdef EXTRA_MODE
                    case 1:
                        albedo.g = 0.0;
                        break;
                    #endif
                    default:
                        break;
                    }
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        assertConverted(this.convert());
    }

    @Test
    void macroNamingFunctionCallsThatFunction() throws Exception {
        this.terrain("""
                #version 120
                #define CURVE 1 //[1 2]
                varying vec2 texCoord;
                uniform sampler2D texture;
                vec3 linear(vec3 color) { return color; }
                vec3 gamma(vec3 color) { return pow(color, vec3(2.2)); }
                #if CURVE == 1
                #define encode linear
                #else
                #define encode gamma
                #endif
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    gl_FragData[0] = vec4(encode(albedo.rgb), 1.0);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(file(conversion, "passes/gbuffers_terrain.avsl").contains("gamma("));
    }

    @Test
    void macroCalledFromMacroBodyGetsOverloadForItsArgument() throws Exception {
        this.terrain("""
                #version 120
                #define clamp01(x) clamp(x, 0.0, 1.0)
                #define fsign(x) (clamp01(x * 1e35) * 2.0 - 1.0)
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    albedo.rgb = clamp01(albedo.rgb);
                    albedo.a = fsign(albedo.a);
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(conversion.files().values().stream().anyMatch(bytes -> new String(bytes, StandardCharsets.UTF_8).contains("float clamp01(float x)")));
    }

    @Test
    void redeclaredBuiltinIsDropped() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                float tanh(float x) {
                    return (exp(x) - exp(-x)) / (exp(x) + exp(-x));
                }
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    albedo.r = tanh(albedo.r);
                    gl_FragData[0] = albedo;
                }
                """);
        assertConverted(this.convert());
    }

    @Test
    void functionCopyKeepsOnlyArmsItsOptionBranchAllows() throws Exception {
        this.terrain("""
                #version 120
                %s TINTED
                varying vec2 texCoord;
                uniform sampler2D texture;
                vec3 shade(
                    vec3 color,
                #ifdef TINTED
                    vec3 tint,
                #endif
                    float strength
                ) {
                #ifdef TINTED
                    color *= tint;
                #endif
                    return color * strength;
                }
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                #ifdef TINTED
                    albedo.rgb = shade(albedo.rgb, vec3(0.5), 2.0);
                #else
                    albedo.rgb = shade(albedo.rgb, 2.0);
                #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        assertConverted(this.convert());
    }

    @Test
    void optionBranchesDeclaringOneNameWithTwoTypesShareTheFirst() throws Exception {
        this.terrain("""
                #version 120
                %s COLORED
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                #ifdef COLORED
                    vec3 light = albedo.rgb;
                #else
                    float light = albedo.a;
                #endif
                    albedo.rgb *= light;
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(file(conversion, "passes/gbuffers_terrain.avsl").contains("light = vec3("));
    }

    @Test
    void declaredOutputPassedToFunctionIsItsValue() throws Exception {
        this.terrain("""
                #version 150
                in vec2 texCoord;
                uniform sampler2D gtexture;
                /* DRAWBUFFERS:0 */
                layout(location = 0) out vec4 color;
                vec4 darken(vec4 value) { return value * 0.5; }
                void main() {
                    color = texture(gtexture, texCoord);
                    color = darken(color);
                }
                """);
        this.write("gbuffers_terrain.vsh", """
                #version 150
                in vec2 vaUV0;
                in vec3 vaPosition;
                out vec2 texCoord;
                uniform mat4 modelViewMatrix;
                uniform mat4 projectionMatrix;
                void main() {
                    texCoord = vaUV0;
                    gl_Position = projectionMatrix * modelViewMatrix * vec4(vaPosition, 1.0);
                }
                """);
        assertConverted(this.convert());
    }

    @Test
    void macroDefinedInsideItsOptionBlockExpandsThere() throws Exception {
        this.terrain("""
                #version 120
                #define FOG_I 100 //[50 100 150]
                varying vec2 texCoord;
                uniform sampler2D texture;
                float fog(float distance) {
                    #if FOG_I != 100
                        #define FOG_IM FOG_I * 0.01
                        distance *= FOG_IM;
                    #endif
                    return distance;
                }
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    albedo.r = fog(albedo.r);
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("FOG_IM"));
    }

    @Test
    void macroDefinedInNestedOptionBranchesExpandsInEach() throws Exception {
        this.terrain("""
                #version 120
                #define AMBIENT_MULT 100 //[50 100 150]
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #if AMBIENT_MULT != 100
                        #if AMBIENT_MULT < 100
                            #define AMBIENT_MULT_M (AMBIENT_MULT - 100) * 0.006
                            albedo.r *= AMBIENT_MULT_M;
                        #else
                            #define AMBIENT_MULT_M (AMBIENT_MULT - 100) * 0.002
                            albedo.g *= AMBIENT_MULT_M;
                        #endif
                    #endif
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("AMBIENT_MULT_M"));
    }

    @Test
    void readOfUndeclaredTextureIsZero() throws Exception {
        this.terrain("""
                #version 120
                %s COLORED_LIGHT
                varying vec2 texCoord;
                uniform sampler2D texture;
                #ifdef COLORED_LIGHT
                uniform sampler3D floodfill;
                uniform usampler2D voxels;
                #endif
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef COLORED_LIGHT
                    albedo.rgb += texture3D(floodfill, vec3(texCoord, 0.5)).rgb;
                    albedo.r += float(texelFetch(voxels, ivec2(0), 0).r);
                    albedo.b += float(textureSize(floodfill, 0).x);
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertFalse(pass.contains("floodfill") || pass.contains("voxels"), pass);
        assertTrue(pass.contains("uvec4(0)"), pass);
        assertTrue(conversion.report().unprovided().containsAll(List.of("floodfill", "voxels")), conversion.report().unprovided().toString());
    }

    @Test
    void functionHandedUndeclaredTextureReadsZero() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                uniform sampler3D lighttex0;
                vec3 sampleLight(sampler3D light, vec3 position) {
                    return texture3D(light, position).rgb;
                }
                vec3 blockLight(sampler3D light, vec3 position) {
                    return sampleLight(light, position) * 2.0;
                }
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    albedo.rgb += blockLight(lighttex0, vec3(texCoord, 0.5));
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(String.join("\n", conversion.files().keySet().stream().filter(path -> path.endsWith(".avsl")).map(path -> file(conversion, path)).toList()).contains("texture(lighttex0"));
    }

    @Test
    void declarationsTwoOptionBlocksShareAreDeclaredOnce() throws Exception {
        this.terrain("""
                #version 120
                #define FORMAT 0 //[0 1]
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #if FORMAT == 0
                    float emissive = albedo.r;
                    #endif
                    #if FORMAT == 1
                    float emissive = albedo.g;
                    #endif
                    albedo.rgb *= emissive;
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertEquals(1, pass.split("float emissive;", -1).length - 1, pass);
    }

    @Test
    void textureCallOnOptionChoiceOfTexturesChoosesTheCall() throws Exception {
        this.write("composite.vsh", FULLSCREEN_VERTEX);
        this.write("composite.fsh", """
                #version 120
                %s PREVIOUS
                #ifdef PREVIOUS
                #define SOURCE colortex5
                #else
                #define SOURCE colortex0
                #endif
                varying vec2 texCoord;
                uniform sampler2D colortex0;
                uniform sampler2D colortex5;
                void main() {
                    gl_FragData[0] = texture2DLod(SOURCE, texCoord, 1.0);
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/composite.avsl");
        assertTrue(pass.contains("textureLod(colortex5, texCoord, 1.0)") && pass.contains("textureLod(colortex0, texCoord, 1.0)"), pass);
    }

    @Test
    void optionalOperandsBecomeTernariesOverTheirOptions() throws Exception {
        this.terrain("""
                #version 120
                %s RING1
                #define RING2
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    vec3 flare = (
                        #ifdef RING1
                        albedo.rgb * 0.5 +
                        #endif
                        #ifdef RING2
                        albedo.gbr +
                        #endif
                        vec3(0.0)
                    );
                    bool lit = albedo.a > 0.5
                        #ifdef RING1
                        || albedo.r > 0.5
                        #endif
                    ;
                    gl_FragData[0] = vec4(lit ? flare : albedo.rgb, 1.0);
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("albedo.rgb * 0.5") && pass.contains("albedo.gbr") && pass.contains("vec3(0)") && pass.contains("albedo.r > 0.5"), pass);
        assertEquals(1, pass.split("vec3 flare", -1).length - 1, pass);
    }

    @Test
    void elseBranchesInOptionBlocksJoinTheIfChain() throws Exception {
        this.terrain("""
                #version 120
                %s EMERALD
                #define DIAMOND
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    int id = int(albedo.a * 10.0);
                    if (id == 1) albedo.r = 1.0;
                    #ifdef EMERALD
                    #ifdef DIAMOND
                    else if (id == 2) albedo.g = 1.0;
                    #endif
                    #endif
                    else if (id == 3) {
                        albedo.b = 1.0;
                    }
                    #ifdef DIAMOND
                    else albedo.rgb *= 0.5;
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("albedo.g = 1.0;") && pass.contains("albedo.b = 1.0;") && pass.contains("albedo.rgb *= 0.5;"), pass);
        assertFalse(conversion.report().notes().stream().anyMatch(note -> note.contains("kept the branch of the default options")), String.join("\n", conversion.report().notes()));
    }

    @Test
    void helperIncludedAfterDifferentSectionCommentsIsOneFunction() throws Exception {
        this.write("common.glsl", "float halve(float value) {\n    return value * 0.5;\n}\n");
        this.write("gbuffers_terrain.vsh", """
                #version 120
                varying vec2 texCoord;
                //Common Functions//
                #include "/common.glsl"
                void main() {
                    texCoord = gl_MultiTexCoord0.xy * halve(2.0);
                    gl_Position = ftransform();
                }
                """);
        this.write("gbuffers_terrain.fsh", """
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                //Includes//
                #include "/common.glsl"
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord) * halve(1.0);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String all = String.join("\n", conversion.files().keySet().stream().filter(path -> path.endsWith(".avsl")).map(path -> file(conversion, path)).toList());
        assertEquals(1, all.split("float halve", -1).length - 1, all);
    }

    @Test
    void firstTargetHoldsTheDisplayEncodedColour() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord);
                    gl_FragData[1] = vec4(1.0);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        List<String> targets = conversion.files().entrySet().stream().filter(entry -> entry.getKey().endsWith(".avsl")).flatMap(entry -> new String(entry.getValue(), StandardCharsets.UTF_8).lines()).filter(line -> line.startsWith("target ")).toList();
        assertEquals(1, targets.stream().filter(line -> line.contains("surface(")).count(), targets.toString());
        assertTrue(targets.stream().anyMatch(line -> line.startsWith("target colortex0 ") && line.contains(" surface(gamma_color)")), targets.toString());
    }

    @Test
    void programsWithoutGeometryAreNotLeftOut() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord);
                }
                """);
        this.write("gbuffers_spidereyes.vsh", VERTEX);
        this.write("gbuffers_spidereyes.fsh", "#version 120\nvoid main() { gl_FragData[0] = vec4(1.0); }\n");
        AvelPackConverter.Report report = this.convert().report();
        assertEquals(1, report.programs());
        assertEquals(List.of(), report.leftOut());
    }

    @Test
    void computeProgramsBecomeComputePassesWithOptionSizedImagesAndBuffers() throws Exception {
        this.terrain("""
                #version 430
                varying vec2 texCoord;
                uniform sampler2D texture;
                uniform usampler3D voxel_sampler;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    albedo.r += float(texelFetch(voxel_sampler, ivec3(0), 0).r);
                    gl_FragData[0] = albedo;
                }
                """);
        this.write("shadowcomp.csh", """
                #version 430
                #define VOLUME 64 //[64 128]
                layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
                #if VOLUME == 64
                const ivec3 workGroups = ivec3(8, 1, 8);
                #else
                const ivec3 workGroups = ivec3(16, 1, 16);
                #endif
                layout(r16ui) uniform uimage3D voxel_img;
                layout(std430, binding = 0) buffer counters {
                    uint counts[];
                };
                shared uint seen;
                void main() {
                    seen = 0u;
                    barrier();
                    atomicAdd(counts[gl_LocalInvocationIndex], 1u);
                    imageStore(voxel_img, ivec3(gl_GlobalInvocationID), uvec4(seen));
                }
                """);
        this.write("shaders.properties", """
                screen = VOLUME
                image.voxel_img = voxel_sampler red_integer r16ui unsigned_short true false VOLUME 8 VOLUME
                #if VOLUME == 64
                    bufferObject.0 = 1024
                #else
                    bufferObject.0 = 4096
                #endif
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        StringBuilder sources = new StringBuilder();
        for (Map.Entry<String, byte[]> converted : conversion.files().entrySet()) {
            if (converted.getKey().endsWith(".avsl")) sources.append(new String(converted.getValue(), StandardCharsets.UTF_8));
        }
        assertTrue(sources.indexOf("groups(8, 1, 8)") >= 0, sources::toString);
        assertTrue(sources.indexOf("groups(16, 1, 16)") >= 0, sources::toString);
        assertTrue(sources.indexOf("compute(8, 8, 8)") >= 0, sources::toString);
        assertTrue(sources.indexOf("image voxel_img : R16UI size(128, 8, 128) when(VOLUME == 128) size(64, 8, 64)") >= 0, sources::toString);
        assertTrue(sources.indexOf("buffer counters size(4096) when(VOLUME != 64) size(1024) {") >= 0, sources::toString);
        assertTrue(sources.indexOf("imageLoad(voxel_img, ivec3(0))") >= 0, sources::toString);
    }

    @Test
    void setupProgramBecomesAComputePassThatRunsOnce() throws Exception {
        this.terrain(FRAGMENT);
        this.write("setup.csh", "#version 430\nlayout(local_size_x = 8) in;\nvoid main() {}\n");
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String passes = conversion.files().entrySet().stream().filter(entry -> entry.getKey().startsWith("passes/")).map(entry -> new String(entry.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("\n"));
        assertTrue(passes.contains("pass setup_compute once "), passes);
    }

    @Test
    void gpuShader4LookupsAndConstParametersConvert() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                vec4 brighten(const in vec4 color) {
                    return color * 2.0;
                }
                void main() {
                    gl_FragData[0] = brighten(texelFetch2D(texture, ivec2(texCoord * 16.0), 0)) * float(textureSize2D(texture, 0).x);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("texelFetch(") && pass.contains("textureSize("), pass);
    }

    @Test
    void customUniformNamedLikeHostUniformKeepsItsExpression() throws Exception {
        this.write("shaders.properties", "uniform.vec2.texelSize = vec2(2.0 / viewWidth, 2.0 / viewHeight)\n");
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                uniform vec2 texelSize;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord + texelSize);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(file(conversion, "resources.avsl").contains("uniform vec2 texelSize_ = vec2("), file(conversion, "resources.avsl"));
        assertTrue(file(conversion, "passes/gbuffers_terrain.avsl").contains("texCoord + texelSize_"), file(conversion, "passes/gbuffers_terrain.avsl"));
    }

    @Test
    void macroWithOptionAndConstantAlternativesIsOneFunction() throws Exception {
        this.terrain("""
                #version 120
                %s UPSCALE
                #define SCALE 0.5 // [0.5 0.75]
                #ifdef UPSCALE
                #define RENDER_SCALE vec2(SCALE, SCALE)
                #else
                #define RENDER_SCALE vec2(1.0, 1.0)
                #endif
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord * RENDER_SCALE);
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String all = String.join("\n", conversion.files().keySet().stream().filter(path -> path.endsWith(".avsl")).map(path -> file(conversion, path)).toList());
        assertFalse(all.contains("const vec2 RENDER_SCALE"), all);
        assertTrue(all.contains("texCoord * RENDER_SCALE()"), all);
    }

    @Test
    void hostUniformDeclaredWithIrisTypeIsConverted() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                uniform int hideGUI;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord) * (hideGUI >= 1 ? 0.5 : 1.0);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(file(conversion, "passes/gbuffers_terrain.avsl").contains("int(hideGUI) >= 1"), file(conversion, "passes/gbuffers_terrain.avsl"));
    }

    @Test
    void localNamedLikeStageGlobalIsRenamedFromItsDeclaration() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                vec4 offsetRead(vec2 offset) {
                    vec2 texCoord = texCoord + offset;
                    return texture2D(texture, texCoord);
                }
                void main() {
                    vec2 texCoord = texCoord * 0.5;
                    gl_FragData[0] = texture2D(texture, texCoord) + offsetRead(vec2(0.1));
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("vec2 texCoord_ = texCoord * 0.5;") && pass.contains(", texCoord_) + offsetRead(vec2(0.1), texCoord)"), pass);
    }

    @Test
    void programEnabledOnIrisRuns() throws Exception {
        this.write("shaders.properties", "program.gbuffers_terrain.enabled = MATERIALS && IS_IRIS\n");
        this.terrain("""
                #version 120
                %s MATERIALS
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord);
                    #ifdef MATERIALS
                    gl_FragData[0].a = 1.0;
                    #endif
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("when(MATERIALS"), pass);
        assertFalse(pass.contains("&& 1") || pass.contains("&& 0"), pass);
    }

    @Test
    void constantCallingPackFunctionBecomesStageLocal() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                float halve(float value) {
                    return value * 0.5;
                }
                const float HALF = halve(1.0);
                void main() {
                    gl_FragData[0] = texture2D(texture, texCoord) * HALF;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("const float HALF"), file(conversion, "passes/gbuffers_terrain.avsl"));
    }

    @Test
    void declaredOutputFollowsDrawBuffersOfItsOptionPath() throws Exception {
        this.terrain("""
                #version 330
                %s SPLIT
                in vec2 texCoord;
                uniform sampler2D texture;
                #ifdef SPLIT
                /* DRAWBUFFERS:1 */
                #else
                /* DRAWBUFFERS:2 */
                #endif
                layout(location = 0) out vec4 color;
                void main() {
                    color = texture(texture, texCoord);
                }
                """.formatted(DISABLED));
        this.write("gbuffers_terrain.vsh", "#version 330\nout vec2 texCoord;\nvoid main() {\n    texCoord = gl_MultiTexCoord0.xy;\n    gl_Position = ftransform();\n}\n");
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("colortex1") && pass.contains("colortex2"), pass);
    }

    @Test
    void globalIncludedUnderTwoOptionsPrecedesItsReaders() throws Exception {
        this.write("lib/derivatives.glsl", "#ifndef INCLUDE_DERIVATIVES\n#define INCLUDE_DERIVATIVES\nvec2 dcdx = dFdx(texCoord);\n#endif\n");
        this.terrain("""
                #version 120
                %s NORMALS
                %s PARALLAX
                varying vec2 texCoord;
                uniform sampler2D texture;
                #ifdef NORMALS
                #include "/lib/derivatives.glsl"
                vec2 mip = dcdx * 8.0;
                #endif
                #ifdef PARALLAX
                #include "/lib/derivatives.glsl"
                #endif
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef NORMALS
                    albedo.rg += mip;
                    #endif
                    #ifdef PARALLAX
                    albedo.rg += dcdx;
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED, DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.indexOf("vec2 dcdx") < pass.indexOf("vec2 mip"), pass);
    }

    @Test
    void structDeclaredWithVariableIsStructAndGlobal() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                uniform sampler2D texture;
                struct Text {
                    vec4 result;
                    int base;
                } text;
                void tint() {
                    text.result = vec4(0.5);
                }
                void main() {
                    tint();
                    gl_FragData[0] = texture2D(texture, texCoord) * text.result;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertTrue(file(conversion, "passes/gbuffers_terrain.avsl").contains("Text text"));
    }

    @Test
    void storageBlockBecomesBufferOrReadsZeroWithoutBufferObject() throws Exception {
        this.write("shaders.properties", "bufferObject.1 = 64\n");
        this.write("lib/buffers.glsl", """
                #ifdef SHADOW
                    #define SSBO_QUALIFIER
                #else
                    #define SSBO_QUALIFIER readonly
                #endif
                layout(std430, binding = 1) buffer counters { vec4 sums[4]; } countersSSBO;
                #if PLAYER_REF == 1
                    layout(std430, binding = 2) SSBO_QUALIFIER buffer unsized { uvec4 data[]; } unsizedSSBO;
                #endif
                """);
        this.terrain("""
                #version 430
                #define PLAYER_REF 1 //[-1 1]
                in vec2 texCoord;
                uniform sampler2D gtexture;
                #include "/lib/buffers.glsl"
                void main() {
                    vec4 albedo = texture(gtexture, texCoord);
                    countersSSBO.sums[0] = albedo;
                    unsizedSSBO.data[0] = uvec4(1u);
                    albedo.r += float(unsizedSSBO.data[1].x) + countersSSBO.sums[1].g;
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("sums[0] = albedo;") && !pass.contains("SSBO") && pass.contains("uvec4(0)"), pass);
        String resources = file(conversion, "resources.avsl");
        assertTrue(resources.contains("buffer counters size(64)") && !resources.contains("unsized"), resources);
    }

    @Test
    void storageBlockMemberOfAStructTypeDeclaresTheStructWithTheBuffer() throws Exception {
        this.write("shaders.properties", "bufferObject.3 = 256\n");
        this.terrain("""
                #version 430
                in vec2 texCoord;
                uniform sampler2D gtexture;
                struct Corner {
                    ivec3 low;
                };
                struct Bounds {
                    Corner head, feet;
                };
                layout(std430, binding = 3) buffer playerBuffer { vec3 points[4]; Bounds bounds; } playerSSBO;
                void reset() {
                    playerSSBO.bounds = Bounds(Corner(ivec3(0)), Corner(ivec3(1)));
                }
                void main() {
                    vec4 albedo = texture(gtexture, texCoord);
                    reset();
                    albedo.r += float(playerSSBO.bounds.head.low.x);
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String resources = file(conversion, "resources.avsl");
        assertTrue(resources.contains("struct Corner") && resources.indexOf("struct Corner") < resources.indexOf("struct Bounds") && resources.indexOf("struct Bounds") < resources.indexOf("buffer playerBuffer"), resources);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("struct"), file(conversion, "passes/gbuffers_terrain.avsl"));
    }

    @Test
    void parameterNamedLikeAStageInputStillPassesTheInputToCallees() throws Exception {
        this.terrain("""
                #version 120
                varying vec2 texCoord;
                varying float glow;
                uniform sampler2D texture;
                float beams() {
                    return glow * 2.0;
                }
                vec4 light(inout float glow) {
                    glow += 0.25;
                    return vec4(beams() + glow);
                }
                void main() {
                    float strength = 0.5;
                    gl_FragData[0] = texture2D(texture, texCoord) * light(strength);
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("inout float glow_") && pass.contains("glow_ += 0.25") && pass.contains("beams(glow)"), pass);
    }

    @Test
    void undefinedOptionIsOffAfterTheUndef() throws Exception {
        this.write("lib/material.glsl", "#ifdef BOKEH\n    bokeh(albedo);\n#endif\n");
        this.terrain("""
                #version 120
                #define BOKEH
                #define REFLECTIONS 1 //[-1 1]
                varying vec2 texCoord;
                uniform sampler2D texture;
                void mirror(inout vec4 albedo) {
                    #if REFLECTIONS > 0
                        #undef BOKEH
                        #include "/lib/material.glsl"
                    #endif
                }
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    mirror(albedo);
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("bokeh"));
    }

    @Test
    void macroDefinedOnlyUnderAnyOfItsUsePathIsExpanded() throws Exception {
        this.terrain("""
                #version 120
                #define LIGHTING 0 //[0 1]
                #define REFLECTIONS -1 //[-1 1]
                #if REFLECTIONS > 0 && LIGHTING == 0
                    #define MISSING_ERROR
                #endif
                #if LIGHTING > 0 || defined MISSING_ERROR
                    #define tint(color) { color.r = 1.0; }
                #endif
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef MISSING_ERROR
                        tint(albedo)
                    #endif
                    gl_FragData[0] = albedo;
                }
                """);
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertFalse(file(conversion, "passes/gbuffers_terrain.avsl").contains("tint"));
    }

    @Test
    void toggleDefinedUnderAConditionIsOffWhereTheConditionFails() throws Exception {
        this.terrain("""
                #version 120
                #define LIGHTING 0 //[0 1]
                #if LIGHTING > 0
                    #define FOG
                    %s HAZE
                #endif
                varying vec2 texCoord;
                uniform sampler2D texture;
                void main() {
                    vec4 albedo = texture2D(texture, texCoord);
                    #ifdef FOG
                        albedo.r = 1.0;
                    #endif
                    #ifdef HAZE
                        albedo.g = 1.0;
                    #endif
                    gl_FragData[0] = albedo;
                }
                """.formatted(DISABLED));
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        String pass = file(conversion, "passes/gbuffers_terrain.avsl");
        assertTrue(pass.contains("if (LIGHTING > 0 && FOG) {"), pass);
        assertTrue(pass.contains("if (LIGHTING > 0 && HAZE) {"), pass);
    }

    @Test
    void materialPropertiesBecomeGroupsThatKeepTheirNumbers() throws Exception {
        this.terrain(FRAGMENT);
        this.write("block.properties", """
                block.10004=minecraft:short_grass fern
                block.10008=oak_log:axis=y %minecraft:leaves short_grass
                #if MC_VERSION >= 11300
                block.10012=minecraft:stone
                #else
                block.10012=stone:0
                #endif
                layer.translucent=glass
                """);
        this.write("item.properties", "item.40000=torch\n");
        AvelPackConverter.Conversion conversion = this.convert();
        assertConverted(conversion);
        assertEquals("""
                blocks BLOCK_10004("minecraft:short_grass", "minecraft:fern") = 10004;
                blocks BLOCK_10008("minecraft:oak_log[axis=y]", "#minecraft:leaves") = 10008;
                blocks BLOCK_10012("minecraft:stone") = 10012;
                items ITEM_40000("minecraft:torch") = 40000;
                """, file(conversion, "materials.avsl"));
        assertTrue(file(conversion, "pack.avsl").contains("import \"materials.avsl\";"));
        assertTrue(conversion.report().notes().stream().anyMatch(note -> note.contains("render layer overrides (translucent)")), conversion.report().notes()::toString);
    }

    /** Converts every pack under {@code -Davel.shaderpacks=<folder>}; each must convert at least one program. */
    @Test
    void convertsShaderpacks() throws Exception {
        String folder = System.getProperty("avel.shaderpacks");
        assumeTrue(folder != null, "set avel.shaderpacks to a folder of shader pack zips");
        List<Path> packs;
        try (Stream<Path> files = Files.list(Path.of(folder))) {
            packs = files.filter(path -> path.toString().endsWith(".zip")).sorted().toList();
        }
        for (Path pack : packs) {
            AvelPackConverter.Report report;
            try (AvelPackSource source = AvelPackLoader.open(pack)) {
                report = AvelPackConverter.convert(source, AvelTestPrelude.BIOMES, (step, done, total) -> {
                }).report();
            }
            System.out.println(pack.getFileName() + ": " + report.converted() + " of " + report.programs() + ", left out " + report.leftOut());
            assertTrue(report.converted() > 0, pack.getFileName() + ": " + report.problems());
        }
    }
}

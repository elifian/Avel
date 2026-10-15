package dev.elifian.chaoslumen.common.glsl.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class LumenGlslTransformerTest {
    static final int MODERN_GLSL = 460;
    private static final int GL32_GLSL = 150;
    private static final String VERTEX = """
            #version 120
            varying vec2 texcoord;
            void main() {
                gl_Position = ftransform();
                texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
            }
            """;
    private static final String FRAG_DATA = """
            #version 120
            varying vec2 texcoord;
            uniform sampler2D colortex0;
            void main() {
                /* DRAWBUFFERS:047 */
                gl_FragData[0] = texture2D(colortex0, texcoord);
                gl_FragData[2] = vec4(1.0);
            }
            """;

    @Test
    void fragDataLocations() {
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, FRAG_DATA, new int[] {0, 4, 7}, null, MODERN_GLSL);
        String fragment = result.stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("#version 330 core", line(fragment, "#version"));
        assertEquals("layout(location = 2) out vec4 lumen_out_2;", line(fragment, "out vec4 lumen_out_2"));
        assertEquals("lumen_out_0 = texture(colortex0, texcoord);", line(fragment, "lumen_out_0 = "));
        assertEquals("lumen_out_2 = vec4(1.0);", line(fragment, "lumen_out_2 = "));
        assertNull(line(fragment, "lumen_out_1"));
        assertEquals(Map.of("lumen_out_0", 0, "lumen_out_2", 2), result.outputs());
    }

    @Test
    void gl32FragDataByName() {
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, FRAG_DATA, new int[] {0, 4, 7}, null, GL32_GLSL);
        String fragment = result.stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("#version 150 core", line(fragment, "#version"));
        assertEquals("#version 150 core", line(result.stages().get(LumenShaderStage.VERTEX), "#version"));
        assertEquals("out vec4 lumen_out_2;", line(fragment, "out vec4 lumen_out_2"));
        assertEquals(Map.of("lumen_out_0", 0, "lumen_out_2", 2), result.outputs());
    }

    @Test
    void gl32DropsLayouts() {
        String fragment = """
                #version 330 core
                in vec2 texcoord;
                layout(binding = 3) uniform sampler2D colortex3;
                layout(location = 1) out vec4 albedo;
                void main() {
                    albedo = texture(colortex3, texcoord);
                }
                """;
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, fragment, new int[] {0, 3}, null, GL32_GLSL);
        String text = result.stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("#version 150 core", line(text, "#version"));
        assertEquals("uniform sampler2D colortex3;", line(text, "uniform sampler2D colortex3"));
        assertEquals("out vec4 albedo;", line(text, "out vec4 albedo"));
        assertEquals(Map.of("albedo", 1), result.outputs());
    }

    @Test
    void gl32RejectsStorageBuffer() {
        String fragment = """
                #version 120
                layout(std430, binding = 0) buffer LightData { vec4 lights[]; };
                void main() {
                    gl_FragData[0] = lights[0];
                }
                """;
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, fragment, new int[] {0}, null, GL32_GLSL);
        assertEquals(List.of("fragment: uses images/SSBOs/shared memory, which need GLSL 430; this GPU supports GLSL 150"), result.errors());
    }

    @Test
    void constantOverrides() {
        String fragment = """
                #version 120
                const int shadowMapResolution = 4096;
                const float shadowDistance = 128.0;
                void main() {
                    gl_FragData[0] = vec4(float(shadowMapResolution), shadowDistance, 0.0, 1.0);
                }
                """;
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL, Map.of(),
                Map.of("shadowMapResolution", "1024", "shadowDistance", "64"), List.of());
        String text = result.stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("const int shadowMapResolution = 1024;", line(text, "const int shadowMapResolution"));
        assertEquals("const float shadowDistance = 64.0;", line(text, "const float shadowDistance"));
    }

    @Test
    void unknownUniforms() {
        String fragment = """
                #version 120
                uniform float frameTimeCounter;
                uniform float notProvidedAnywhere;
                uniform float velocity;
                uniform float eyeBrightnessM;
                void main() {
                    gl_FragData[0] = vec4(frameTimeCounter + notProvidedAnywhere + velocity + eyeBrightnessM);
                }
                """;
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL,
                Map.of("eyeBrightnessM", "float"), Map.of(), List.of());
        String text = result.stages().get(LumenShaderStage.FRAGMENT);
        assertEquals(List.of("notProvidedAnywhere"), result.unknownUniforms());
        assertEquals("uniform float notProvidedAnywhere;", line(text, "uniform float notProvidedAnywhere"));
        assertEquals("lumen_out_0 = vec4(frameTimeCounter + notProvidedAnywhere + lumenVelocity + eyeBrightnessM);", line(text, "lumen_out_0 = "));
    }

    @Test
    void skySun() {
        String fragment = """
                #version 120
                uniform float sunAngle;
                uniform vec3 sunPosition;
                void main() {
                    gl_FragData[0] = vec4(sunPosition, sunAngle);
                }
                """;
        int[] drawBuffers = {0};
        LumenTransformedProgram composite = transform(LumenProgramKind.COMPOSITE, fragment, drawBuffers, null, MODERN_GLSL);
        LumenTransformedProgram skyBasic = transform(LumenProgramKind.GBUFFERS_SKYBASIC, fragment, drawBuffers, LumenVertexLayouts.vanillaPositionTex(), MODERN_GLSL);
        LumenTransformedProgram terrain = transform(LumenProgramKind.GBUFFERS_TERRAIN, fragment, drawBuffers, LumenVertexLayouts.vanillaBlock(), MODERN_GLSL);
        assertEquals("lumen_out_0 = vec4(lumenSkySunPosition, lumenSkySunAngle);", line(composite.stages().get(LumenShaderStage.FRAGMENT), "lumen_out_0 = "));
        assertEquals("lumen_out_0 = vec4(lumenSkySunPosition, lumenSkySunAngle);", line(skyBasic.stages().get(LumenShaderStage.FRAGMENT), "lumen_out_0 = "));
        assertEquals("lumen_out_0 = vec4(sunPosition, sunAngle);", line(terrain.stages().get(LumenShaderStage.FRAGMENT), "lumen_out_0 = "));
    }

    @Test
    void sodiumAlbedoMips() {
        String fragment = """
                #version 120
                uniform sampler2D tex;
                uniform sampler2D colortex0;
                varying vec2 texcoord;
                void main() {
                    vec4 albedo = texture2D(tex, texcoord) + texture2DLod(tex, texcoord, 2.0);
                    gl_FragData[0] = albedo + texture2D(colortex0, texcoord);
                }
                """;
        for (LumenVertexLayout layout : List.of(LumenVertexLayouts.sodium08(), LumenVertexLayouts.sodium05(), LumenVertexLayouts.embeddium03())) {
            String text = transform(LumenProgramKind.GBUFFERS_TERRAIN, fragment, new int[] {0}, layout, MODERN_GLSL).stages().get(LumenShaderStage.FRAGMENT);
            assertEquals("vec4 albedo = lumen_albedoTexture(tex, texcoord) + lumen_albedoTextureLod(tex, texcoord, 2.0);", line(text, "vec4 albedo = "));
            assertEquals("lumen_out_0 = albedo + texture(colortex0, texcoord);", line(text, "lumen_out_0 = "));
        }
        String vanilla = transform(LumenProgramKind.GBUFFERS_TERRAIN, fragment, new int[] {0}, LumenVertexLayouts.vanillaBlock(), MODERN_GLSL).stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("vec4 albedo = texture(tex, texcoord) + textureLod(tex, texcoord, 2.0);", line(vanilla, "vec4 albedo = "));
    }

    @Test
    void tessellationStages() {
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        stages.put(LumenShaderStage.VERTEX, """
                #version 330 compatibility
                out vec2 vtexcoord;
                void main() {
                    vtexcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
                    gl_Position = gl_ModelViewMatrix * gl_Vertex;
                }
                """);
        stages.put(LumenShaderStage.TESS_CONTROL, """
                #version 400 compatibility
                layout(vertices = 3) out;
                in vec2 vtexcoord[];
                out vec2 ctexcoord[];
                void main() {
                    ctexcoord[gl_InvocationID] = vtexcoord[gl_InvocationID];
                    gl_out[gl_InvocationID].gl_Position = gl_in[gl_InvocationID].gl_Position;
                    gl_TessLevelOuter[0] = 2.0;
                    gl_TessLevelInner[0] = 2.0;
                }
                """);
        stages.put(LumenShaderStage.TESS_EVALUATION, """
                #version 400 compatibility
                layout(triangles, equal_spacing, ccw) in;
                in vec2 ctexcoord[];
                out vec2 texcoord;
                void main() {
                    texcoord = gl_TessCoord.x * ctexcoord[0] + gl_TessCoord.y * ctexcoord[1];
                    vec4 position = gl_TessCoord.x * gl_in[0].gl_Position + gl_TessCoord.y * gl_in[1].gl_Position;
                    gl_Position = gl_ProjectionMatrix * position;
                }
                """);
        stages.put(LumenShaderStage.FRAGMENT, """
                #version 330 compatibility
                uniform sampler2D gtexture;
                in vec2 texcoord;
                void main() {
                    gl_FragData[0] = texture2D(gtexture, texcoord);
                }
                """);
        LumenProgramKind kind = LumenProgramKind.GBUFFERS_TERRAIN;
        LumenProgramSource program = new LumenProgramSource(LumenDimension.OVERWORLD, LumenProgramId.of(kind), kind.fileName(), stages,
                new LumenProgramDirectives(new int[] {0}, null, null, null, null, null, null, false));
        LumenTransformedProgram result = LumenGlslTransformer.transform(program, context(kind, new int[] {0}, LumenVertexLayouts.vanillaBlock(),
                MODERN_GLSL, Map.of(), Map.of(), List.of()));
        assertEquals(List.of(), result.errors());
        assertEquals("#version 330 core", line(result.stages().get(LumenShaderStage.VERTEX), "#version"));
        assertEquals("#version 400 core", line(result.stages().get(LumenShaderStage.TESS_CONTROL), "#version"));
        assertEquals("#version 400 core", line(result.stages().get(LumenShaderStage.TESS_EVALUATION), "#version"));
        assertEquals("#version 330 core", line(result.stages().get(LumenShaderStage.FRAGMENT), "#version"));
        assertEquals("vtexcoord = (textureMatrix * vec4(lumen_vertex_uv0(), 0.0, 1.0)).xy;", line(result.stages().get(LumenShaderStage.VERTEX), "vtexcoord = "));
        assertEquals("gl_Position = projectionMatrix * position;", line(result.stages().get(LumenShaderStage.TESS_EVALUATION), "gl_Position = "));
    }

    @Test
    void hookAfterMain() {
        String fragment = """
                #version 120
                void main() {
                    gl_FragData[0] = vec4(1.0);
                }
                """;
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL, Map.of(), Map.of(), List.of(darken()));
        String text = result.stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("""
                void main() {
                    lumen_pack_main();
                #define lumen_gcolor lumen_out_0
                    {
                    lumen_gcolor.rgb *= 0.5;
                    }
                }
                """, text.substring(text.indexOf("void main() {")));
    }

    @Test
    void gcolorAlias() {
        String basic = """
                #version 120
                void main() {
                    gl_FragData[0] = vec4(1.0);
                    gl_FragData[1] = vec4(0.5);
                }
                """;
        String declared = """
                #version 330 compatibility
                /* RENDERTARGETS: 2,0 */
                layout(location = 0) out vec4 history;
                layout(location = 1) out vec4 color;
                void main() {
                    history = vec4(1.0);
                    color = history;
                }
                """;
        String terrain = transform(LumenProgramKind.GBUFFERS_TERRAIN, basic, new int[] {3, 0}, LumenVertexLayouts.vanillaBlock(), MODERN_GLSL,
                Map.of(), Map.of(), List.of(darken())).stages().get(LumenShaderStage.FRAGMENT);
        String composite = transform(LumenProgramKind.COMPOSITE, declared, new int[] {2, 0}, null, MODERN_GLSL,
                Map.of(), Map.of(), List.of(darken())).stages().get(LumenShaderStage.FRAGMENT);
        assertEquals("#define lumen_gcolor lumen_out_1", line(terrain, "#define lumen_gcolor"));
        assertEquals("#define lumen_out_1 color", line(composite, "#define lumen_out_1"));
        assertEquals("#define lumen_gcolor color", line(composite, "#define lumen_gcolor"));
    }

    @Test
    void fixedFunctionState() {
        String fragment = """
                #version 120
                void main() {
                    gl_FragColor = gl_FrontMaterial.diffuse;
                }
                """;
        LumenTransformedProgram result = transform(LumenProgramKind.COMPOSITE, fragment, null, null, MODERN_GLSL);
        assertEquals("#error lumen: gl_FrontMaterial (fixed-function state) is not supported", line(result.stages().get(LumenShaderStage.FRAGMENT), "#error"));
        assertEquals(List.of("fragment: gl_FrontMaterial (fixed-function state) is not supported"), result.errors());
    }

    @Test
    void storageBufferBindings() {
        String compute = """
                #version 450 core
                layout(local_size_x = 1) in;
                buffer exposure { float average; } exposureData;
                layout(std140) restrict buffer tiles { vec4 values[]; };
                void main() { exposureData.average = values[0].x; }
                """;
        LumenTransformedProgram result = transformCompute(compute, Map.of("exposure", 0, "tiles", 3));
        String text = result.stages().get(LumenShaderStage.COMPUTE);
        assertEquals("#version 450 core", line(text, "#version"));
        assertEquals("layout(std430, binding = 0) buffer exposure { float average; } exposureData;", line(text, "buffer exposure"));
        assertEquals("layout(std140, binding = 3) restrict buffer tiles { vec4 values[]; };", line(text, "buffer tiles"));
        assertEquals(List.of("compute: buffer tiles is not in this pass's reads or writes"), transformCompute(compute, Map.of("exposure", 0)).errors());
    }

    static String line(String text, String needle) {
        int at = text.indexOf(needle);
        if (at < 0) {
            return null;
        }
        return text.substring(text.lastIndexOf('\n', at) + 1, text.indexOf('\n', at)).strip();
    }

    static ResourceLocation testShader(String name) {
//#if MC >= 1.21.1
        return ResourceLocation.fromNamespaceAndPath("lumentest", "shaders/transformer/" + name + ".glsl");
//#else
       //$$ return new ResourceLocation("lumentest", "shaders/transformer/" + name + ".glsl");
//#endif
    }

    private static LumenShaderInjection darken() {
        return LumenShaderInjection.builder("lumentest").hook(LumenShaderHook.FRAGMENT_AFTER, testShader("darken_fragment_after")).build();
    }

    private static LumenTransformedProgram transform(LumenProgramKind kind, String fragment, int[] drawBuffers, LumenVertexLayout layout, int maxGlsl) {
        return transform(kind, fragment, drawBuffers, layout, maxGlsl, Map.of(), Map.of(), List.of());
    }

    private static LumenTransformedProgram transform(LumenProgramKind kind, String fragment, int[] drawBuffers, LumenVertexLayout layout, int maxGlsl,
            Map<String, String> customUniforms, Map<String, String> constantOverrides, List<LumenShaderInjection> injections) {
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        stages.put(LumenShaderStage.VERTEX, VERTEX);
        stages.put(LumenShaderStage.FRAGMENT, fragment);
        LumenProgramSource program = new LumenProgramSource(LumenDimension.OVERWORLD, LumenProgramId.of(kind), kind.fileName(), stages,
                new LumenProgramDirectives(drawBuffers, null, null, null, null, null, null, false));
        return LumenGlslTransformer.transform(program, context(kind, drawBuffers, layout, maxGlsl, customUniforms, constantOverrides, injections));
    }

    private static LumenTransformedProgram transformCompute(String compute, Map<String, Integer> storageBuffers) {
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        stages.put(LumenShaderStage.COMPUTE, compute);
        LumenProgramSource program = new LumenProgramSource(LumenDimension.ROOT, new LumenProgramId(LumenProgramKind.COMPOSITE, 0), "measure", stages,
                new LumenProgramDirectives(null, new int[] {1, 1, 1}, null, new int[] {1, 1, 1}, null, Map.of(), storageBuffers, false));
        return LumenGlslTransformer.transform(program, context(LumenProgramKind.COMPOSITE, null, null, MODERN_GLSL, Map.of(), Map.of(), List.of()));
    }

    private static LumenTransformContext context(LumenProgramKind kind, int[] drawBuffers, LumenVertexLayout layout, int maxGlsl,
            Map<String, String> customUniforms, Map<String, String> constantOverrides, List<LumenShaderInjection> injections) {
        return new LumenTransformContext(kind, layout, drawBuffers, customUniforms, injections, null, maxGlsl, constantOverrides,
                LumenGbufferLayout.defaults(), true, false);
    }
}

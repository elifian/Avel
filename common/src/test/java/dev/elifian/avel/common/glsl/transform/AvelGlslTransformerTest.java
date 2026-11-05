package dev.elifian.avel.common.glsl.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelProgramDirectives;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class AvelGlslTransformerTest {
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
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, FRAG_DATA, new int[] {0, 4, 7}, null, MODERN_GLSL);
        String fragment = result.stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("#version 330 core", line(fragment, "#version"));
        assertEquals("layout(location = 2) out vec4 avel_out_2;", line(fragment, "out vec4 avel_out_2"));
        assertEquals("avel_out_0 = texture(colortex0, texcoord);", line(fragment, "avel_out_0 = "));
        assertEquals("avel_out_2 = vec4(1.0);", line(fragment, "avel_out_2 = "));
        assertNull(line(fragment, "avel_out_1"));
        assertEquals(Map.of("avel_out_0", 0, "avel_out_2", 2), result.outputs());
    }

    @Test
    void gl32FragDataByName() {
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, FRAG_DATA, new int[] {0, 4, 7}, null, GL32_GLSL);
        String fragment = result.stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("#version 150 core", line(fragment, "#version"));
        assertEquals("#version 150 core", line(result.stages().get(AvelShaderStage.VERTEX), "#version"));
        assertEquals("out vec4 avel_out_2;", line(fragment, "out vec4 avel_out_2"));
        assertEquals(Map.of("avel_out_0", 0, "avel_out_2", 2), result.outputs());
    }

    @Test
    void interfaceBlocksBecomeNamedVaryings() {
        String vertex = """
                #version 330 core
                out VertexData {
                    vec4 color;
                    flat uint materialId;
                } vOut;
                void main() {
                    gl_Position = ftransform();
                    vOut.color = vec4(1.0);
                    vOut.materialId = 3u;
                }
                """;
        String fragment = """
                #version 330 core
                in VertexData {
                    vec4 color;
                    flat uint materialId;
                } vIn;
                layout(location = 0) out vec4 albedo;
                void main() {
                    albedo = vIn.color * float(vIn.materialId);
                }
                """;
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, vertex, fragment, new int[] {0}, null, MODERN_GLSL, Map.of(), Map.of(), List.of());
        String vertexText = result.stages().get(AvelShaderStage.VERTEX);
        String fragmentText = result.stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("out vec4 VertexData_color_vsh;", line(vertexText, "out vec4 VertexData_color_vsh"));
        assertEquals("out flat uint VertexData_materialId_vsh;", line(vertexText, "out flat uint VertexData_materialId_vsh"));
        assertEquals("in vec4 VertexData_color_vsh;", line(fragmentText, "in vec4 VertexData_color_vsh"));
        assertEquals("in flat uint VertexData_materialId_vsh;", line(fragmentText, "in flat uint VertexData_materialId_vsh"));
        assertEquals("albedo = VertexData_color_vsh   * float(VertexData_materialId_vsh  );", line(fragmentText, "albedo = "));
    }

    @Test
    void geometryBlocksKeepInputAndOutputApart() {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, "#version 330 core\nout Data { vec2 uv; } vOut;\nvoid main() { gl_Position = ftransform(); vOut.uv = vec2(0.0); }\n");
        stages.put(AvelShaderStage.GEOMETRY, """
                #version 330 core
                layout(triangles) in;
                layout(triangle_strip, max_vertices = 3) out;
                in Data { vec2 uv; } vIn[];
                out Data { vec2 uv; } vOut;
                void main() {
                    for (int i = 0; i < 3; i++) {
                        gl_Position = gl_in[i].gl_Position;
                        vOut.uv = vIn[i].uv;
                        EmitVertex();
                    }
                }
                """);
        stages.put(AvelShaderStage.FRAGMENT, "#version 330 core\nin Data { vec2 uv; } vIn;\nlayout(location = 0) out vec4 albedo;\nvoid main() { albedo = vec4(vIn.uv, 0.0, 1.0); }\n");
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.COMPOSITE), "composite", stages, new AvelProgramDirectives(new int[] {0}, null, null, null, null, null, null));
        AvelTransformedProgram result = AvelGlslTransformer.transform(program, context(AvelProgramKind.COMPOSITE, new int[] {0}, null, MODERN_GLSL, Map.of(), Map.of(), List.of()));
        String geometry = result.stages().get(AvelShaderStage.GEOMETRY);
        assertEquals("in vec2 Data_uv_vsh[];", line(geometry, "in vec2 Data_uv_vsh"));
        assertEquals("out vec2 Data_uv_gsh;", line(geometry, "out vec2 Data_uv_gsh"));
        assertEquals("Data_uv_gsh   = Data_uv_vsh[i]  ;", line(geometry, "Data_uv_gsh   ="));
        assertEquals("in vec2 Data_uv_gsh;", line(result.stages().get(AvelShaderStage.FRAGMENT), "in vec2 Data_uv_gsh"));
    }

    @Test
    void perVertexRedeclarationIsDropped() {
        String vertex = """
                #version 330 core
                out gl_PerVertex { vec4 gl_Position; };
                void main() {
                    gl_Position = ftransform();
                }
                """;
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, vertex, "#version 330 core\nlayout(location = 0) out vec4 albedo;\nvoid main() { albedo = vec4(1.0); }\n", new int[] {0}, null, MODERN_GLSL, Map.of(), Map.of(), List.of());
        assertNull(line(result.stages().get(AvelShaderStage.VERTEX), "gl_PerVertex"));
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
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0, 3}, null, GL32_GLSL);
        String text = result.stages().get(AvelShaderStage.FRAGMENT);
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
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, GL32_GLSL);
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
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL, Map.of(), Map.of("shadowMapResolution", "1024", "shadowDistance", "64"), List.of());
        String text = result.stages().get(AvelShaderStage.FRAGMENT);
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
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL, Map.of("eyeBrightnessM", "float"), Map.of(), List.of());
        String text = result.stages().get(AvelShaderStage.FRAGMENT);
        assertEquals(List.of("notProvidedAnywhere"), result.unknownUniforms());
        assertEquals("uniform float notProvidedAnywhere;", line(text, "uniform float notProvidedAnywhere"));
        assertEquals("avel_out_0 = vec4(frameTimeCounter + notProvidedAnywhere + avelVelocity + eyeBrightnessM);", line(text, "avel_out_0 = "));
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
        AvelTransformedProgram composite = transform(AvelProgramKind.COMPOSITE, fragment, drawBuffers, null, MODERN_GLSL);
        AvelTransformedProgram skyBasic = transform(AvelProgramKind.GBUFFERS_SKYBASIC, fragment, drawBuffers, AvelVertexLayouts.vanillaPositionTex(), MODERN_GLSL);
        AvelTransformedProgram terrain = transform(AvelProgramKind.GBUFFERS_TERRAIN, fragment, drawBuffers, AvelVertexLayouts.vanillaBlock(), MODERN_GLSL);
        assertEquals("avel_out_0 = vec4(avelSkySunPosition, avelSkySunAngle);", line(composite.stages().get(AvelShaderStage.FRAGMENT), "avel_out_0 = "));
        assertEquals("avel_out_0 = vec4(avelSkySunPosition, avelSkySunAngle);", line(skyBasic.stages().get(AvelShaderStage.FRAGMENT), "avel_out_0 = "));
        assertEquals("avel_out_0 = vec4(sunPosition, sunAngle);", line(terrain.stages().get(AvelShaderStage.FRAGMENT), "avel_out_0 = "));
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
        for (AvelVertexLayout layout : List.of(AvelVertexLayouts.sodium08(), AvelVertexLayouts.sodium05(), AvelVertexLayouts.embeddium03())) {
            String text = transform(AvelProgramKind.GBUFFERS_TERRAIN, fragment, new int[] {0}, layout, MODERN_GLSL).stages().get(AvelShaderStage.FRAGMENT);
            assertEquals("vec4 albedo = avel_albedoTexture(tex, texcoord) + avel_albedoTextureLod(tex, texcoord, 2.0);", line(text, "vec4 albedo = "));
            assertEquals("avel_out_0 = albedo + texture(colortex0, texcoord);", line(text, "avel_out_0 = "));
        }
        String vanilla = transform(AvelProgramKind.GBUFFERS_TERRAIN, fragment, new int[] {0}, AvelVertexLayouts.vanillaBlock(), MODERN_GLSL).stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("vec4 albedo = texture(tex, texcoord) + textureLod(tex, texcoord, 2.0);", line(vanilla, "vec4 albedo = "));
    }

    @Test
    void tessellationStages() {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, """
                #version 330 compatibility
                out vec2 vtexcoord;
                void main() {
                    vtexcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
                    gl_Position = gl_ModelViewMatrix * gl_Vertex;
                }
                """);
        stages.put(AvelShaderStage.TESS_CONTROL, """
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
        stages.put(AvelShaderStage.TESS_EVALUATION, """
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
        stages.put(AvelShaderStage.FRAGMENT, """
                #version 330 compatibility
                uniform sampler2D gtexture;
                in vec2 texcoord;
                void main() {
                    gl_FragData[0] = texture2D(gtexture, texcoord);
                }
                """);
        AvelProgramKind kind = AvelProgramKind.GBUFFERS_TERRAIN;
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(kind), kind.fileName(), stages, new AvelProgramDirectives(new int[] {0}, null, null, null, null, null, null));
        AvelTransformedProgram result = AvelGlslTransformer.transform(program, context(kind, new int[] {0}, AvelVertexLayouts.vanillaBlock(), MODERN_GLSL, Map.of(), Map.of(), List.of()));
        assertEquals(List.of(), result.errors());
        assertEquals("#version 330 core", line(result.stages().get(AvelShaderStage.VERTEX), "#version"));
        assertEquals("#version 400 core", line(result.stages().get(AvelShaderStage.TESS_CONTROL), "#version"));
        assertEquals("#version 400 core", line(result.stages().get(AvelShaderStage.TESS_EVALUATION), "#version"));
        assertEquals("#version 330 core", line(result.stages().get(AvelShaderStage.FRAGMENT), "#version"));
        assertEquals("vtexcoord = (textureMatrix * vec4(avel_vertex_uv0(), 0.0, 1.0)).xy;", line(result.stages().get(AvelShaderStage.VERTEX), "vtexcoord = "));
        assertEquals("gl_Position = projectionMatrix * position;", line(result.stages().get(AvelShaderStage.TESS_EVALUATION), "gl_Position = "));
    }

    @Test
    void hookAfterMain() {
        String fragment = """
                #version 120
                void main() {
                    gl_FragData[0] = vec4(1.0);
                }
                """;
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL, Map.of(), Map.of(), List.of(darken()));
        String text = result.stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("""
                void main() {
                    avel_pack_main();
                #define avel_gcolor avel_out_0
                    {
                    avel_gcolor.rgb *= 0.5;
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
        String terrain = transform(AvelProgramKind.GBUFFERS_TERRAIN, basic, new int[] {3, 0}, AvelVertexLayouts.vanillaBlock(), MODERN_GLSL, Map.of(), Map.of(), List.of(darken())).stages().get(AvelShaderStage.FRAGMENT);
        String composite = transform(AvelProgramKind.COMPOSITE, declared, new int[] {2, 0}, null, MODERN_GLSL, Map.of(), Map.of(), List.of(darken())).stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("#define avel_gcolor avel_out_1", line(terrain, "#define avel_gcolor"));
        assertEquals("#define avel_out_1 color", line(composite, "#define avel_out_1"));
        assertEquals("#define avel_gcolor color", line(composite, "#define avel_gcolor"));
    }

    @Test
    void fixedFunctionState() {
        String fragment = """
                #version 120
                void main() {
                    gl_FragColor = gl_FrontMaterial.diffuse;
                }
                """;
        AvelTransformedProgram result = transform(AvelProgramKind.COMPOSITE, fragment, null, null, MODERN_GLSL);
        assertEquals("#error avel: gl_FrontMaterial (fixed-function state) is not supported", line(result.stages().get(AvelShaderStage.FRAGMENT), "#error"));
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
        AvelTransformedProgram result = transformCompute(compute, Map.of("exposure", 0, "tiles", 3));
        String text = result.stages().get(AvelShaderStage.COMPUTE);
        assertEquals("#version 450 core", line(text, "#version"));
        assertEquals("layout(std430, binding = 0) buffer exposure { float average; } exposureData;", line(text, "buffer exposure"));
        assertEquals("layout(std140, binding = 3) restrict buffer tiles { vec4 values[]; };", line(text, "buffer tiles"));
        assertEquals(List.of("compute: buffer tiles is not in this pass's reads or writes"), transformCompute(compute, Map.of("exposure", 0)).errors());
    }

    @Test
    void modDrawLayoutKeepsItsStorageBindingsAndVersion() {
        AvelVertexLayout layout = AvelVertexLayouts.registerModDraw("test_storage_layout", List.of(), "layout(std430, binding = 5) restrict readonly buffer LayoutInstances { uint layoutInstances[]; };\nvoid avel_vertex_init() {}\n", 0, 460);
        String vertex = """
                #version 450 core
                buffer exposure { float average; } exposureData;
                void main() { gl_Position = vec4(exposureData.average + float(layoutInstances[0])); }
                """;
        String fragment = """
                #version 450 core
                layout(location = 0) out vec4 color;
                void main() { color = vec4(1.0); }
                """;
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, vertex);
        stages.put(AvelShaderStage.FRAGMENT, fragment);
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.GBUFFERS_TERRAIN), "gbuffers_terrain", stages, new AvelProgramDirectives(new int[] {0}, null, null, null, null, Map.of(), Map.of("exposure", 2)));
        AvelTransformedProgram result = AvelGlslTransformer.transform(program, context(AvelProgramKind.GBUFFERS_TERRAIN, new int[] {0}, layout, MODERN_GLSL, Map.of(), Map.of(), List.of()));
        String text = result.stages().get(AvelShaderStage.VERTEX);
        assertEquals(List.of(), result.errors());
        assertEquals("#version 460 core", line(text, "#version"));
        assertEquals("layout(std430, binding = 5) restrict readonly buffer LayoutInstances { uint layoutInstances[]; };", line(text, "buffer LayoutInstances"));
        assertEquals("layout(std430, binding = 2) buffer exposure { float average; } exposureData;", line(text, "buffer exposure"));
    }

    @Test
    void zeroInitialisesPrivateVariables() {
        String fragment = """
                #version 330 core
                in vec2 texcoord;
                float shared_value;
                const float kept = 2.0;
                float blend(float amount, out vec2 extra) {
                    float local, scaled = amount;
                    vec3 weights[2];
                    for (int i = 0; i < 2; i++) {
                        float step;
                        step = float(i);
                        local += step + weights[i].x;
                    }
                    extra = texcoord;
                    return local + scaled;
                }
                layout(location = 0) out vec4 albedo;
                void main() {
                    bool ready;
                    uvec2 cell;
                    albedo = vec4(blend(shared_value, texcoord));
                    if (ready) {
                        albedo += float(cell.x);
                    }
                }
                """;
        String text = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL).stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("float shared_value = float(0);", line(text, "float shared_value"));
        assertEquals("const float kept = 2.0;", line(text, "const float kept"));
        assertEquals("float blend(float amount, out vec2 extra) {", line(text, "float blend"));
        assertEquals("float local = float(0), scaled = amount;", line(text, "float local"));
        assertEquals("vec3 weights[2]; for (int avel_zero_0 = 0; avel_zero_0 < 2; avel_zero_0++) { weights[avel_zero_0] = vec3(0); }", line(text, "vec3 weights"));
        assertEquals("for (int i = 0; i < 2; i++) {", line(text, "for (int i"));
        assertEquals("float step;", line(text, "float step"));
        assertEquals("bool ready = bool(0);", line(text, "bool ready"));
        assertEquals("uvec2 cell = uvec2(0);", line(text, "uvec2 cell"));
    }

    @Test
    void zeroInitialisesStructsAndConstantLengthArrays() {
        String fragment = """
                #version 330 core
                const int COUNT = 2 + 1;
                struct Light {
                    vec3 color;
                    float taps[COUNT];
                };
                layout(location = 0) out vec4 albedo;
                vec2 offsets[COUNT];
                void main() {
                    Light lights[2];
                    float grid[COUNT][2];
                    switch (COUNT) {
                        case 3:
                            Light spare;
                            albedo = vec4(spare.color, lights[1].taps[0] + grid[0][1] + offsets[0].x);
                            break;
                        default:
                            albedo = vec4(0.0);
                    }
                }
                """;
        String text = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL).stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("Light lights[2]; for (int avel_zero_0 = 0; avel_zero_0 < 2; avel_zero_0++) { lights[avel_zero_0].color = vec3(0); for (int avel_zero_1 = 0; avel_zero_1 < COUNT; avel_zero_1++) { lights[avel_zero_0].taps[avel_zero_1] = float(0); } }", line(text, "Light lights"));
        assertEquals("float grid[COUNT][2]; for (int avel_zero_0 = 0; avel_zero_0 < COUNT; avel_zero_0++) { for (int avel_zero_1 = 0; avel_zero_1 < 2; avel_zero_1++) { grid[avel_zero_0][avel_zero_1] = float(0); } }", line(text, "float grid"));
        assertEquals("Light spare; spare.color = vec3(0); for (int avel_zero_0 = 0; avel_zero_0 < COUNT; avel_zero_0++) { spare.taps[avel_zero_0] = float(0); }", line(text, "Light spare"));
        assertEquals("vec2 offsets[COUNT];", line(text, "vec2 offsets"));
    }

    @Test
    void vertexPositionIsInvariant() {
        String text = transform(AvelProgramKind.COMPOSITE, FRAG_DATA, new int[] {0}, null, MODERN_GLSL).stages().get(AvelShaderStage.VERTEX);
        assertEquals("invariant gl_Position;", line(text, "invariant gl_Position"));
    }

    @Test
    void sixteenBitTypesAreWidened() {
        String fragment = """
                #version 450
                #extension GL_AMD_gpu_shader_half_float : require
                #extension GL_EXT_shader_explicit_arithmetic_types_int16 : require
                in f16vec2 texcoord;
                layout(location = 0) out f16vec4 albedo;
                void main() {
                    float16_t gain = 0.5hf;
                    uint16_t mask = 3us;
                    albedo = f16vec4(texcoord * gain, float16_t(mask), 1.0hf);
                }
                """;
        String text = transform(AvelProgramKind.COMPOSITE, fragment, new int[] {0}, null, MODERN_GLSL).stages().get(AvelShaderStage.FRAGMENT);
        assertEquals("in vec2 texcoord;", line(text, "in vec2 texcoord"));
        assertEquals("layout(location = 0) out vec4 albedo;", line(text, "out vec4 albedo"));
        assertEquals("float gain = 0.5;", line(text, "float gain"));
        assertEquals("uint mask = 3u;", line(text, "uint mask"));
        assertEquals("albedo = vec4(texcoord * gain, float(mask), 1.0);", line(text, "albedo = "));
        assertNull(line(text, "#extension"));
    }

    @Test
    void swayTimeLeavesParametersOfTheSameNameAlone() {
        String vertex = """
                #version 120
                uniform float frameTimeCounter;
                float wave(float x, float frameTimeCounter) { return sin(x + frameTimeCounter); }
                void main() {
                    gl_Position = ftransform() + vec4(wave(1.0, frameTimeCounter));
                }
                """;
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, vertex);
        stages.put(AvelShaderStage.FRAGMENT, FRAG_DATA);
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.GBUFFERS_TERRAIN), "gbuffers_terrain", stages, new AvelProgramDirectives(new int[] {0}, null, null, null, null, null, null));
        AvelTransformContext context = new AvelTransformContext(AvelProgramKind.GBUFFERS_TERRAIN, AvelVertexLayouts.vanillaBlock(), new int[] {0}, Map.of(), List.of(), null, MODERN_GLSL, Map.of(), AvelGbufferLayout.defaults(), true, true, false);
        String text = AvelGlslTransformer.transform(program, context).stages().get(AvelShaderStage.VERTEX);
        assertEquals("float wave(float x, float avel_pack_frameTimeCounter) { return sin(x + avel_pack_frameTimeCounter); }", line(text, "float wave("));
        assertTrue(text.contains("wave(1.0, frameTimeCounter)"), text);
    }

    static String line(String text, String needle) {
        int at = text.indexOf(needle);
        if (at < 0) return null;
        return text.substring(text.lastIndexOf('\n', at) + 1, text.indexOf('\n', at)).strip();
    }

    static ResourceLocation testShader(String name) {
//#if MC >= 1.21.1
        return ResourceLocation.fromNamespaceAndPath("aveltest", "shaders/transformer/" + name + ".glsl");
//#else
       //$$ return new ResourceLocation("aveltest", "shaders/transformer/" + name + ".glsl");
//#endif
    }

    private static AvelShaderInjection darken() {
        return AvelShaderInjection.builder("aveltest").hook(AvelShaderHook.FRAGMENT_AFTER, testShader("darken_fragment_after")).build();
    }

    private static AvelTransformedProgram transform(AvelProgramKind kind, String fragment, int[] drawBuffers, AvelVertexLayout layout, int maxGlsl) {
        return transform(kind, fragment, drawBuffers, layout, maxGlsl, Map.of(), Map.of(), List.of());
    }

    private static AvelTransformedProgram transform(AvelProgramKind kind, String fragment, int[] drawBuffers, AvelVertexLayout layout, int maxGlsl, Map<String, String> customUniforms, Map<String, String> constantOverrides, List<AvelShaderInjection> injections) {
        return transform(kind, VERTEX, fragment, drawBuffers, layout, maxGlsl, customUniforms, constantOverrides, injections);
    }

    private static AvelTransformedProgram transform(AvelProgramKind kind, String vertex, String fragment, int[] drawBuffers, AvelVertexLayout layout, int maxGlsl, Map<String, String> customUniforms, Map<String, String> constantOverrides, List<AvelShaderInjection> injections) {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, vertex);
        stages.put(AvelShaderStage.FRAGMENT, fragment);
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(kind), kind.fileName(), stages, new AvelProgramDirectives(drawBuffers, null, null, null, null, null, null));
        return AvelGlslTransformer.transform(program, context(kind, drawBuffers, layout, maxGlsl, customUniforms, constantOverrides, injections));
    }

    private static AvelTransformedProgram transformCompute(String compute, Map<String, Integer> storageBuffers) {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.COMPUTE, compute);
        AvelProgramSource program = new AvelProgramSource(AvelDimension.ROOT, new AvelProgramId(AvelProgramKind.COMPOSITE, 0), "measure", stages, new AvelProgramDirectives(null, new int[] {1, 1, 1}, null, new int[] {1, 1, 1}, null, Map.of(), storageBuffers));
        return AvelGlslTransformer.transform(program, context(AvelProgramKind.COMPOSITE, null, null, MODERN_GLSL, Map.of(), Map.of(), List.of()));
    }

    private static AvelTransformContext context(AvelProgramKind kind, int[] drawBuffers, AvelVertexLayout layout, int maxGlsl, Map<String, String> customUniforms, Map<String, String> constantOverrides, List<AvelShaderInjection> injections) {
        return new AvelTransformContext(kind, layout, drawBuffers, customUniforms, injections, null, maxGlsl, constantOverrides, AvelGbufferLayout.defaults(), true, false, false);
    }
}

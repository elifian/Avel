package dev.elifian.avel.common.runtime.program;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.shader.AvelVaryingType;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.graph.AvelNativeSurface;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelHostUniform;
import dev.elifian.avel.common.shader.host.AvelHostUniforms;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A Flywheel instance layout, composed as AvelFlywheelProgram registers it, feeds a pack's vertex inputs through its own GLSL. */
final class AvelVertexDecodesTest {
    private static final String SCENE = """
            target sceneTex : RGBA8 output;
            pass terrain draws(terrain_solid) {
                vertex {
                    out vec4 color = vertex.color;
                    out vec4 uvs = vec4(vertex.uv0, vertex.uv2);
                    out vec3 normal = vertex.normal;
                    position = projectionMatrix * modelViewMatrix * vertex.position;
                }
                fragment {
                    sceneTex = color * uvs + vec4(normal, 1.0);
                }
            }
            """;
    /** Reads every input a scene function wraps, the entity colour the vertex stage forwards and the albedo it biases. */
    private static final String SCENE_FEATURES = """
            target sceneTex : RGBA8 output;
            pass terrain draws(terrain_solid) {
                vertex {
                    out vec4 color = vertex.color;
                    out vec2 uv = vertex.uv0;
                    out vec2 light = vertex.uv2;
                    position = projectionMatrix * modelViewMatrix * vertex.position;
                }
                fragment {
                    vec4 albedo = texture(gtexture, uv) * textureLod(gtexture, uv, 1.0) * textureGrad(gtexture, uv, dFdx(uv), dFdy(uv));
                    sceneTex = albedo * color * entityColor + vec4(light, 0.0, 0.0);
                }
            }
            """;
    /** Targets holding the surface, written in an order other than their declaration, so output locations are shuffled. */
    private static final String SURFACE_SCENE = """
            target sceneTex : RGBA16F surface(color) output;
            target normalTex : RGBA16 surface(normal);
            target lightTex : RGBA8 surface(lightmap: rg, material: b);
            pass terrain draws(terrain_solid) {
                vertex {
                    out vec4 color = vertex.color;
                    out vec2 uv = vertex.uv0;
                    out vec3 normal = vertex.normal;
                    position = projectionMatrix * modelViewMatrix * vertex.position;
                }
                fragment {
                    lightTex = vec4(0.0, 0.0, 0.0, 1.0);
                    normalTex = vec4(normal * 0.5 + 0.5, 1.0);
                    sceneTex = texture(gtexture, uv) * color * entityColor;
                }
            }
            """;
    /** Varyings pass through a geometry stage, which no host text reaches. */
    private static final String GEOMETRY_SCENE = """
            target sceneTex : RGBA16F surface(color) output;
            pass terrain draws(terrain_solid, far_terrain) {
                vertex {
                    out vec4 color = vertex.color;
                    out vec2 uv = vertex.uv0;
                    position = projectionMatrix * modelViewMatrix * vertex.position;
                }
                geometry(triangles, triangle_strip, 3) {
                    out vec4 shade;
                    out vec2 texUv;
                    for (int corner = 0; corner < 3; corner++) {
                        position = position.in[corner];
                        shade = color[corner];
                        texUv = uv[corner];
                        EmitVertex();
                    }
                    EndPrimitive();
                }
                fragment {
                    sceneTex = texture(gtexture, texUv) * shade * entityColor;
                }
            }
            """;
    /** Waves its vertices with the time, as waving leaves do, and writes two targets. */
    private static final String WAVING_SCENE = """
            target sceneTex : RGBA8 output;
            target normalTex : RGBA16;
            pass terrain draws(terrain_solid) {
                vertex {
                    out vec4 color = vertex.color;
                    vec3 viewPosition = (modelViewMatrix * vertex.position).xyz;
                    viewPosition.x += sin(frameTimeCounter + viewPosition.y) * 0.1;
                    position = projectionMatrix * vec4(viewPosition, 1.0);
                }
                fragment {
                    sceneTex = color;
                    normalTex = color * 0.5;
                }
            }
            """;
    /** Like AvelChaosColoredLight: changes the vertex lights, passes a varying and tints the colour after the pack. */
    private static final AvelShaderInjection COLOURED_LIGHT = AvelShaderInjection.builder("chaoslib")
            .varying("chaoslib_position", AvelVaryingType.VEC3)
            .declarationSource("uniform samplerBuffer chaoslib_ColorVolume;\nvec4 chaoslib_level(vec3 position) {\n    return texelFetch(chaoslib_ColorVolume, int(position.x)) * float(chaoslib_HasColorVoxels);\n}\n")
            .hookSource(AvelShaderHook.VERTEX_BEFORE, "chaoslib_position = avel_position;\navel_dynamicLightColor.rgb *= 0.5;\navel_staticBlockLightmap = max(avel_staticBlockLightmap, avel_uv2.x);")
            .hookSource(AvelShaderHook.FRAGMENT_AFTER, "#ifdef AVEL_GCOLOR_LINEAR\navel_gcolor.rgb = pow(max(avel_gcolor.rgb, 0.0), vec3(1.0 / 2.2));\n#endif\navel_gcolor += chaoslib_level(chaoslib_position);")
            .build();
    private static final AvelShaderInjection REPLACED_ALBEDO = AvelShaderInjection.builder("thermal").replaceAlbedo().hookSource(AvelShaderHook.FRAGMENT_BEFORE, "avel_albedo = vec4(1.0, 0.5, 0.0, 1.0);").build();
    /** Names one output the program writes and one it does not, which skips the hook. */
    private static final AvelShaderInjection NAMED_OUTPUTS = AvelShaderInjection.builder("outputs").hookSource(AvelShaderHook.FRAGMENT_AFTER, "avel_out_1.a = 1.0;").hookSource(AvelShaderHook.FRAGMENT_BEFORE, "float outputs_unused = 0.0;").build();
    private static final AvelShaderInjection MISSING_OUTPUT = AvelShaderInjection.builder("missing").hookSource(AvelShaderHook.FRAGMENT_AFTER, "avel_out_7 = vec4(1.0);").build();
    /** Flywheel's instanced vertex code after AvelFlywheelProgram renamed its main and split off the attributes. */
    private static final String INSTANCED_VERTEX_CODE = """
            float avel_flw_renderTicks;
            float avel_flw_renderSeconds;
            uniform float avel_flwFrameTicks;
            bool avel_flwPreviousPass;
            layout(std140) uniform _FlwFrameUniforms {
                vec3 flw_cameraPos;
                float flw_renderTicks;
                float flw_renderSeconds;
            };
            uniform usamplerBuffer _flw_instances;
            uniform int _flw_baseInstance;
            vec4 flw_vertexPos;
            vec4 flw_vertexColor;
            vec2 flw_vertexTexCoord;
            ivec2 flw_vertexOverlay;
            vec2 flw_vertexLight;
            vec3 flw_vertexNormal;
            struct FlwInstance {
                vec3 position;
                vec4 color;
            };
            FlwInstance _flw_unpackInstance(int index) {
                uvec4 texel = texelFetch(_flw_instances, index);
                return FlwInstance(uintBitsToFloat(texel.xyz), vec4((uvec4(texel.w) >> uvec4(0u, 8u, 16u, 24u)) & 255u) / 255.0);
            }
            void avel_flw_main() {
                FlwInstance instance = _flw_unpackInstance(_flw_baseInstance + gl_InstanceID);
                flw_vertexPos = vec4(_flw_aPos + instance.position + vec3(0.0, sin(avel_flw_renderTicks), 0.0), 1.0);
                flw_vertexColor = instance.color;
                flw_vertexTexCoord = _flw_aTexCoord;
                flw_vertexOverlay = ivec2(0, 10);
                flw_vertexLight = vec2(15.0 / 16.0);
                flw_vertexNormal = _flw_aNormal;
            }
            """;

    @TempDir
    Path directory;

    private static AvelVertexLayout flywheelLayout() {
        String declarations = INSTANCED_VERTEX_CODE + AvelShaderResources.load("layout/flywheel_init.glsl");
        return AvelVertexLayouts.registerModDraw("flywheel:test", List.of("vec3 _flw_aPos", "vec2 _flw_aTexCoord", "vec3 _flw_aNormal"), declarations, 0, 330);
    }

    private static List<AvelLinkedShader> link(AvelShaderVertexFormat format) {
        return link(format, List.of());
    }

    private static List<AvelLinkedShader> link(AvelShaderVertexFormat format, List<AvelHostUniform> customUniforms) {
        return link(SCENE, format, customUniforms);
    }

    private static List<AvelLinkedShader> link(String pack, AvelShaderVertexFormat format, List<AvelHostUniform> customUniforms) {
        return link(check(pack, customUniforms), format);
    }

    private static AvelShaderSession.Result check(String pack, List<AvelHostUniform> customUniforms) {
        String prelude = AvelHostPrelude.generate(false, List.of(), Map.of(), customUniforms);
        AvelShaderSession.Result result = new AvelShaderSession(Map.of("main.avsl", pack, AvelHostPrelude.PATH, prelude)::get, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null))).check("main.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        return result;
    }

    private static List<AvelLinkedShader> link(AvelShaderSession.Result result, AvelShaderVertexFormat format) {
        AvelShaderModule main = result.modules().get("main.avsl");
        return AvelShaderLinker.link(List.copyOf(result.modules().values()), main.passes().get(0).entries(), AvelShaderSpecialization.DEFAULTS.withVertexFormat(format));
    }

    @Test
    void aFlywheelLayoutRunsItsOwnGlslInFrontOfThePackStage() throws IOException, InterruptedException {
        AvelVertexLayout layout = flywheelLayout();
        List<AvelLinkedShader> program = link(AvelVertexDecodes.format(layout, layout.attributes()));
        for (AvelShaderTarget target : List.of(AvelShaderTarget.GLSL_330, AvelShaderTarget.GLSL_410, AvelShaderTarget.GLSL_450)) {
            List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS);
            this.compile(target.toString(), target, emitted);
            AvelShaderReflection vertex = emitted.get(0).reflection();
            assertEquals(List.of("_flw_aPos vec3@0", "_flw_aTexCoord vec2@1", "_flw_aNormal vec3@2"), vertex.vertexInputs().stream().map(input -> input.name() + " " + input.type() + "@" + input.location()).toList());
            assertTrue(vertex.hostDeclarations().contains(new AvelShaderHostCode.Declaration(AvelShaderHostCode.Kind.UNIFORM_BLOCK, "_FlwFrameUniforms", -1)), vertex.hostDeclarations()::toString);
            assertTrue(vertex.hostDeclarations().contains(new AvelShaderHostCode.Declaration(AvelShaderHostCode.Kind.SAMPLER, "_flw_instances", -1)), vertex.hostDeclarations()::toString);
            assertTrue(vertex.hostDeclarations().contains(new AvelShaderHostCode.Declaration(AvelShaderHostCode.Kind.UNIFORM, "avel_flwFrameTicks", -1)), vertex.hostDeclarations()::toString);
            assertTrue(emitted.get(0).text().contains("    avel_vertex_init();\n"), emitted.get(0)::text);
        }
    }

    @Test
    void vertexHooksOfModsMoveTheVertexOfANativePack() throws IOException, InterruptedException {
        AvelShaderInjection lift = AvelShaderInjection.builder("lift").uniformFloat("Height", () -> 1.0f).varying("lift_amount", AvelVaryingType.FLOAT).declarationSource("float lift_wave(float x) { return sin(x) * lift_Height; }").hookSource(AvelShaderHook.VERTEX_BEFORE, "lift_amount = lift_wave(avel_position.x);\navel_position.y += lift_amount;").build();
        AvelHostBlock custom = AvelHostBlock.custom(Map.of("lift_Height", "float"), List.of());
        List<AvelHostBlock> blocks = new ArrayList<>(AvelTestPrelude.HOST_UNIFORMS.blocks().stream().filter(block -> !block.name().equals(custom.name())).toList());
        blocks.add(custom);
        for (AvelVertexLayout layout : hookedLayouts()) {
            AvelShaderVertexFormat format = AvelNativeHooks.format(layout, layout.attributes(), AvelNativeProgram.View.SCENE, List.of(lift), custom, AvelNativeSurface.of(List.of()), List.of(), true, "", new AvelNativeHooks.HostCodes());
            List<AvelLinkedShader> program = link(format, List.of(new AvelHostUniform("lift_Height", AvelHostUniform.Type.FLOAT)));
            List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, AvelShaderTarget.GLSL_330, new AvelHostUniforms(blocks, false));
            this.compile("hooks", AvelShaderTarget.GLSL_330, emitted);
            assertTrue(emitted.get(0).text().contains("    avel_hooked_vertex_init();\n"), emitted.get(0)::text);
        }
    }

    @Test
    void everySceneViewCompilesOnEveryTarget() throws IOException, InterruptedException {
        for (AvelVertexLayout layout : sceneLayouts()) {
            for (AvelNativeProgram.View view : AvelNativeProgram.View.values()) {
                List<AvelLinkedShader> program = link(SCENE_FEATURES, AvelVertexDecodes.sceneFormat(layout, layout.attributes(), view), List.of());
                for (AvelShaderTarget target : List.of(AvelShaderTarget.GLSL_330, AvelShaderTarget.GLSL_410, AvelShaderTarget.GLSL_450, AvelShaderTarget.VULKAN_450)) {
                    if (target.isVulkan && isGlOnly(layout)) continue;
                    this.compile(layout.name() + " " + view + " " + target, target, AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS));
                }
            }
        }
    }

    @Test
    void everyHookKindCompilesOnEveryLayout() throws IOException, InterruptedException {
        Map<String, String> customTypes = Map.of("chaoslib_HasColorVoxels", "int", "avel_decalGridOrigin", "vec3", "avel_decalCount", "int");
        List<AvelHostUniform> customUniforms = List.of(new AvelHostUniform("chaoslib_HasColorVoxels", AvelHostUniform.Type.INT), new AvelHostUniform("avel_decalGridOrigin", AvelHostUniform.Type.VEC3), new AvelHostUniform("avel_decalCount", AvelHostUniform.Type.INT));
        AvelHostBlock custom = AvelHostBlock.custom(customTypes, List.of());
        List<AvelHostBlock> blocks = new ArrayList<>(AvelTestPrelude.HOST_UNIFORMS.blocks().stream().filter(block -> !block.name().equals(custom.name())).toList());
        blocks.add(custom);
        AvelHostUniforms hostUniforms = new AvelHostUniforms(blocks, false);
        AvelShaderSession.Result result = check(SURFACE_SCENE, customUniforms);
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        AvelNativeSurface surface = AvelNativeSurface.of(modules);
        Map<String, AvelShaderInjection> kinds = new LinkedHashMap<>();
        kinds.put("coloured light", COLOURED_LIGHT);
        kinds.put("decal", decal());
        kinds.put("surface effects", surfaceEffects());
        kinds.put("replaced albedo", REPLACED_ALBEDO);
        kinds.put("named outputs", NAMED_OUTPUTS);
        kinds.put("missing output", MISSING_OUTPUT);
        List<AvelVertexLayout> layouts = new ArrayList<>(hookedLayouts());
        layouts.add(AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal")));
        layouts.add(distantHorizonsLayout());
        for (AvelVertexLayout layout : layouts) {
            AvelNativeProgram.View view = AvelVertexLayouts.isAddon(layout) ? AvelNativeProgram.View.FAR_GEOMETRY : AvelNativeProgram.View.SCENE;
            List<List<AvelShaderInjection>> sets = new ArrayList<>();
            for (AvelShaderInjection injection : kinds.values()) sets.add(List.of(injection));
            sets.add(List.copyOf(kinds.values()));
            if (view == AvelNativeProgram.View.FAR_GEOMETRY) sets.add(List.of());
            for (List<AvelShaderInjection> injections : sets) {
                String addonFragment = view == AvelNativeProgram.View.FAR_GEOMETRY ? AvelVertexLayouts.addonFragment(layout) : "";
                List<AvelLinkedShader> program = link(result, AvelNativeHooks.format(layout, layout.attributes(), view, injections, custom, surface, modules, true, addonFragment, new AvelNativeHooks.HostCodes()));
                for (AvelShaderTarget target : List.of(AvelShaderTarget.GLSL_330, AvelShaderTarget.GLSL_410, AvelShaderTarget.GLSL_450)) {
                    List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, hostUniforms);
                    this.compile(layout.name() + " " + injections.size() + " " + target, target, emitted);
                    String fragment = emitted.get(1).text();
                    if (injections.contains(REPLACED_ALBEDO)) assertTrue(fragment.contains("avel_albedo"), fragment);
                    if (injections.contains(COLOURED_LIGHT)) assertTrue(fragment.contains("#define avel_gcolor avel_target_"), fragment);
                    if (injections.size() > 1) assertTrue(fragment.contains("#define AVEL_SURFACE_NORMAL_SOURCE avel_target_"), fragment);
                    if (injections.contains(MISSING_OUTPUT)) assertTrue(fragment.contains("#if defined(avel_out_7)"), fragment);
                    if (view == AvelNativeProgram.View.FAR_GEOMETRY) assertTrue(fragment.contains("avel_foreignShade(avel_gcolor.rgb)"), fragment);
                }
            }
        }
    }

    @Test
    void aProgramWithAGeometryStageTakesVertexHooksOnly() throws IOException, InterruptedException {
        AvelShaderInjection lift = AvelShaderInjection.builder("lift").hookSource(AvelShaderHook.VERTEX_BEFORE, "avel_position.y += 1.0;").hookSource(AvelShaderHook.VERTEX_AFTER, "gl_Position.z *= 0.5;").build();
        AvelShaderSession.Result result = check(GEOMETRY_SCENE, List.of());
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        List<AvelVertexLayout> layouts = new ArrayList<>(hookedLayouts());
        layouts.add(AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal")));
        layouts.add(distantHorizonsLayout());
        for (AvelVertexLayout layout : layouts) {
            AvelNativeProgram.View view = AvelVertexLayouts.isAddon(layout) ? AvelNativeProgram.View.FAR_GEOMETRY : AvelNativeProgram.View.SCENE;
            AvelShaderVertexFormat hooked = AvelNativeHooks.format(layout, layout.attributes(), view, List.of(lift), null, AvelNativeSurface.of(modules), modules, false, "", new AvelNativeHooks.HostCodes());
            for (AvelShaderVertexFormat format : List.of(hooked, AvelVertexDecodes.sceneFormat(layout, layout.attributes(), view))) {
                List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(link(result, format), AvelShaderTarget.GLSL_410, AvelTestPrelude.HOST_UNIFORMS);
                this.compile(layout.name() + " geometry", AvelShaderTarget.GLSL_410, emitted);
                assertFalse(emitted.get(1).text().contains("avel_hooked"), emitted.get(1)::text);
                assertFalse(emitted.get(2).text().contains("avel_hooked"), emitted.get(2)::text);
            }
        }
    }

    @Test
    void aSwayingSceneDrawWritesItsMotionAfterThePackOutputs() throws IOException, InterruptedException {
        AvelShaderInjection lift = AvelShaderInjection.builder("lift").hookSource(AvelShaderHook.VERTEX_BEFORE, "avel_position.y += 1.0;").hookSource(AvelShaderHook.VERTEX_AFTER, "gl_Position.z *= 0.5;").build();
        AvelShaderSession.Result result = check(WAVING_SCENE, List.of());
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        List<AvelVertexLayout> layouts = new ArrayList<>(hookedLayouts());
        layouts.add(AvelVertexLayouts.vanillaEntity());
        layouts.add(AvelVertexLayouts.chaosEngine());
        for (AvelVertexLayout layout : layouts) {
            AvelShaderVertexFormat plain = AvelVertexDecodes.sceneFormat(layout, layout.attributes(), AvelNativeProgram.View.SCENE);
            AvelShaderVertexFormat hooked = AvelNativeHooks.format(layout, layout.attributes(), AvelNativeProgram.View.SCENE, List.of(lift), null, AvelNativeSurface.of(modules), modules, true, "", new AvelNativeHooks.HostCodes());
            for (AvelShaderVertexFormat format : List.of(plain, hooked)) {
                List<AvelLinkedShader> program = link(result, AvelNativeSway.writing(format, layout == AvelVertexLayouts.vanillaEntity()));
                for (AvelShaderTarget target : List.of(AvelShaderTarget.GLSL_330, AvelShaderTarget.GLSL_410, AvelShaderTarget.GLSL_450)) {
                    List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS);
                    this.compile(layout.name() + " sway " + target, target, emitted);
                    List<AvelShaderReflection.FragmentOutput> outputs = emitted.get(1).reflection().fragmentOutputs();
                    assertEquals(List.of(0, 1, 2), outputs.stream().map(AvelShaderReflection.FragmentOutput::location).sorted().toList());
                    assertEquals(new AvelShaderReflection.FragmentOutput(AvelTransformCompiler.SWAY_MOTION_OUTPUT, AvelTransformCompiler.SWAY_MOTION_OUTPUT, Numeric.vector(Scalar.FLOAT, 4), 2), outputs.get(outputs.size() - 1));
                }
            }
        }
    }

    @Test
    void eachViewShadesTheSceneLikeTheGlslPath() {
        AvelVertexLayout layout = AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal"));
        Map<AvelNativeProgram.View, String> vertexTexts = new EnumMap<>(AvelNativeProgram.View.class);
        for (AvelNativeProgram.View view : AvelNativeProgram.View.values()) {
            List<AvelLinkedShader> program = link(SCENE_FEATURES, AvelVertexDecodes.sceneFormat(layout, layout.attributes(), view), List.of());
            vertexTexts.put(view, AvelShaderEmitter.emit(program, AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS).get(0).text());
        }
        assertTrue(vertexTexts.get(AvelNativeProgram.View.SKY).contains("rgb *= avelSunColor"), vertexTexts.get(AvelNativeProgram.View.SKY));
        assertFalse(vertexTexts.get(AvelNativeProgram.View.SCENE).contains("rgb *= avelSunColor"), vertexTexts.get(AvelNativeProgram.View.SCENE));
        assertFalse(vertexTexts.get(AvelNativeProgram.View.SHADOW).contains("avel_dynamicLight"), vertexTexts.get(AvelNativeProgram.View.SHADOW));
        assertTrue(vertexTexts.get(AvelNativeProgram.View.SCENE).contains("avel_dynamicLight"), vertexTexts.get(AvelNativeProgram.View.SCENE));
        assertTrue(vertexTexts.get(AvelNativeProgram.View.FAR_GEOMETRY).contains("avel_verticalShade"), vertexTexts.get(AvelNativeProgram.View.FAR_GEOMETRY));
        assertTrue(vertexTexts.get(AvelNativeProgram.View.SCENE).contains("avel_shownVertical"), vertexTexts.get(AvelNativeProgram.View.SCENE));
    }

    @Test
    void hookedSodiumBiasesTheAlbedoThroughOneInterpolant() {
        AvelVertexLayout layout = AvelVertexLayouts.sodium08();
        AvelShaderInjection lift = AvelShaderInjection.builder("lift").hookSource(AvelShaderHook.VERTEX_BEFORE, "avel_position.y += 1.0;").build();
        List<AvelLinkedShader> program = link(SCENE_FEATURES, AvelNativeHooks.format(layout, layout.attributes(), AvelNativeProgram.View.SCENE, List.of(lift), null, AvelNativeSurface.of(List.of()), List.of(), true, "", new AvelNativeHooks.HostCodes()), List.of());
        String fragment = AvelShaderEmitter.emit(program, AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS).get(1).text();
        assertTrue(fragment.contains("flat in float avel_albedoLodBias;"), fragment);
        assertTrue(fragment.contains("avel_albedoLodBias)"), fragment);
        assertFalse(fragment.contains("avel_io_avel_albedoLodBias"), fragment);
    }

    private static AvelShaderInjection decal() {
        return AvelShaderInjection.builder("avel")
                .define("AVEL_DECAL_CELL_SIZE", 4)
                .define("AVEL_DECAL_GRID_WIDTH", 64)
                .define("AVEL_DECAL_GRID_HEIGHT", 16)
                .define("AVEL_DECAL_BASE_TEXEL", 4096)
                .define("AVEL_DECAL_TEXELS_PER_DECAL", 4)
                .define("AVEL_DECAL_MAX_PER_CELL", 8)
                .declarationSource("uniform samplerBuffer avel_decals;\nuniform sampler2D avel_decalImages;\n")
                .declarationSource(AvelShaderResources.load("decal/decal_functions.glsl"))
                .hookSource(AvelShaderHook.SURFACE, AvelShaderResources.load("decal/decal_surface.glsl"))
                .build();
    }

    private static AvelShaderInjection surfaceEffects() {
        return AvelShaderInjection.builder("avel")
                .varying("avel_effectEmissionPaletteIndex", AvelVaryingType.INT)
                .declarationSource(AvelShaderResources.load("surface_effects/declarations.glsl"))
                .hookSource(AvelShaderHook.VERTEX_AFTER, AvelShaderResources.load("surface_effects/vertex_after.glsl"))
                .hookSource(AvelShaderHook.SURFACE, AvelShaderResources.load("surface_effects/surface.glsl"))
                .build();
    }

    /** As AvelDhIntegration registers it, once per test JVM since layouts stay registered. */
    private static AvelVertexLayout distantHorizonsLayout() {
        AvelVertexLayout known = AvelVertexLayouts.byName("distant_horizons");
        if (known != null) return known;
        return AvelVertexLayouts.registerAddon("distant_horizons", List.of("uvec4 avel_dhPosition", "vec4 avel_dhColor", "uvec4 avel_dhData"), AvelShaderResources.load("compat/distant_horizons/vertex_declarations.glsl"), AvelShaderResources.load("compat/distant_horizons/vertex_init.glsl"), AvelShaderResources.load("compat/distant_horizons/fragment.glsl"));
    }

    private static boolean isGlOnly(AvelVertexLayout layout) {
        return layout.name().startsWith("flywheel");
    }

    @Test
    void anEntityFormatForwardsItsOverlayColourToTheFragmentStage() {
        AvelVertexLayout layout = AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal"));
        List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(link(SCENE_FEATURES, AvelVertexDecodes.sceneFormat(layout, layout.attributes(), AvelNativeProgram.View.SCENE), List.of()), AvelShaderTarget.GLSL_330, AvelTestPrelude.HOST_UNIFORMS);
        assertTrue(emitted.get(0).text().contains("avel_sceneEntityColor("), emitted.get(0)::text);
        assertTrue(emitted.get(1).text().contains("flat in vec4"), emitted.get(1)::text);
    }

    @Test
    void aGlOnlyLayoutRefusesVulkan() {
        AvelVertexLayout layout = flywheelLayout();
        List<AvelLinkedShader> program = link(AvelVertexDecodes.format(layout, layout.attributes()));
        assertThrows(IllegalArgumentException.class, () -> AvelShaderEmitter.emit(program, AvelShaderTarget.VULKAN_450, AvelTestPrelude.HOST_UNIFORMS));
    }

    private void compile(String label, AvelShaderTarget target, List<AvelEmittedShader> emitted) throws IOException, InterruptedException {
        if (!AvelShaderCompilers.isAvailable()) return;
        Path folder = Files.createDirectories(this.directory.resolve(label + System.nanoTime()));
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

    private static List<AvelVertexLayout> sceneLayouts() {
        List<AvelVertexLayout> layouts = new ArrayList<>(hookedLayouts());
        layouts.add(AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal")));
        layouts.add(AvelVertexLayouts.vanilla(List.of("Position", "Color", "UV0", "UV2", "Normal")));
        layouts.add(AvelVertexLayouts.vanilla(List.of("Position", "Color")));
        return layouts;
    }

//#if MC >= 26.3
    //$$ /** Mod hooks run on OpenGL only, where this version has no Sodium layout. */
    //$$ private static List<AvelVertexLayout> hookedLayouts() {
        //$$ return List.of(flywheelLayout());
    //$$ }
//#else
    private static List<AvelVertexLayout> hookedLayouts() {
        return List.of(flywheelLayout(), AvelVertexLayouts.sodium08(), AvelVertexLayouts.sodium05());
    }
//#endif
}

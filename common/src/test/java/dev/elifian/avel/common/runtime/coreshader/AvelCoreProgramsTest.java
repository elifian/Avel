package dev.elifian.avel.common.runtime.coreshader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelCoreProgramsTest {
    private static final String ID = "test:glow";
    private static final String LEGACY_INCLUDES = "vec4 minecraft_mix_light(vec3 first, vec3 second, vec3 normal, vec4 color) { return color * max(0.0, dot(first + second, normal)); }\n";
    private static final String LEGACY_FOG = "float fog_distance(vec3 position, int shape) { return length(position); }\nfloat fog_distance(mat4 view, vec3 position, int shape) { return length(position); }\nvec4 linear_fog(vec4 color, float distance, float start, float end, vec4 fog) { return mix(color, fog, clamp((distance - start) / (end - start), 0.0, 1.0)); }\n";
    private static final Map<String, String> PIPELINE_INCLUDES = Map.of(
            "minecraft:dynamictransforms.glsl", "layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset; };\n",
            "minecraft:projection.glsl", "layout(std140) uniform Projection { mat4 ProjMat; };\n",
            "minecraft:light.glsl", "layout(std140) uniform Lighting { vec3 Light0_Direction; vec3 Light1_Direction; };\n" + LEGACY_INCLUDES,
            "minecraft:globals.glsl", "layout(std140) uniform Globals { ivec3 CameraBlockPos; float GlintAlpha; vec3 CameraOffset; float GameTime; vec2 ScreenSize; int MenuBlurRadius; int UseRgss; };\n",
            "minecraft:fog.glsl", "layout(std140) uniform Fog { vec4 FogColor; float FogEnvironmentalStart; float FogEnvironmentalEnd; float FogRenderDistanceStart; float FogRenderDistanceEnd; float FogSkyEnd; float FogCloudsEnd; };\nfloat fog_spherical_distance(vec3 position) { return length(position); }\nfloat fog_cylindrical_distance(vec3 position) { return max(length(position.xz), abs(position.y)); }\nvec4 apply_fog(vec4 color, float spherical, float cylindrical, float environmentalStart, float environmentalEnd, float renderStart, float renderEnd, vec4 fog) { return mix(color, fog, clamp((spherical - environmentalStart) / (environmentalEnd - environmentalStart), 0.0, 1.0)); }\n");

    @Test
    void sampleLoadsForEveryHostWithUniformLayoutAndDefaults() {
        for (AvelCoreProgram.Host host : AvelCoreProgram.Host.values()) {
            AvelCoreProgram program = compile(host);
            assertEquals(List.of("Tint", "Strength"), program.uniforms().stream().map(AvelCoreProgram.Uniform::name).toList());
            assertEquals(16, program.uniforms().get(1).offset());
            assertEquals(32, program.blockSize());
            assertEquals(0.8f, program.uniforms().get(0).defaults()[1]);
            assertEquals(2, program.pack(AvelCoreProgram.ALL_BINDINGS).injections().size());
            AvelCoreProgram.Shell shell = program.shell(List.of("Position", "Color", "UV0"), Set.of());
            assertEquals(host == AvelCoreProgram.Host.PIPELINE, shell.definition() == null);
        }
    }

    @Test
    void uniformNamedLikeAVanillaInputIsRejected() {
        List<String> problems = new ArrayList<>();
        AvelCoreProgram program = AvelCorePrograms.compile(ID, path -> path.equals(AvelCorePrograms.file(ID)) ? "uniform vec3 Position = vec3(0.0);\nshader {\n    fragment {\n        color.rgb *= Position;\n    }\n}\n" : null, AvelCoreProgram.Host.LEGACY_121, problems);
        assertNull(program);
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("uniform Position takes a name of the vanilla shader")), problems::toString);
    }

    @Test
    void vanillaShellsCompileForEveryHostAndFormat(@TempDir Path directory) throws IOException, InterruptedException {
        assumeTrue(AvelShaderCompilers.isAvailable());
        for (AvelCoreProgram.Host host : AvelCoreProgram.Host.values()) {
            AvelCoreProgram program = compile(host);
            for (List<String> format : List.of(AvelCoreProgram.ALL_ATTRIBUTES, List.of("Position", "Color"))) {
                for (Set<String> bindings : List.of(AvelCoreProgram.ALL_BINDINGS, Set.<String>of())) {
                    AvelCoreProgram.Shell shell = program.shell(format, bindings);
                    String name = host + "_" + format.size() + "_" + bindings.size();
                    Path vertex = Files.writeString(directory.resolve(name + ".vert"), resolveIncludes(shell.vertex()));
                    Path fragment = Files.writeString(directory.resolve(name + ".frag"), resolveIncludes(shell.fragment()));
                    String error = AvelShaderCompilers.link(List.of(vertex, fragment), AvelShaderTarget.GLSL_330);
                    assertNull(error, () -> name + ":\n" + error + AvelShaderCompilers.numbered(shell.vertex()) + AvelShaderCompilers.numbered(shell.fragment()));
                }
            }
        }
    }

    @Test
    void shaderBlockCompilesOnEveryTarget(@TempDir Path directory) throws IOException, InterruptedException {
        assumeTrue(AvelShaderCompilers.isAvailable());
        String prelude = AvelCoreProgram.Host.LEGACY_121.prelude();
        String root = AvelCorePrograms.file(ID);
        AvelShaderSession.Result checked = new AvelShaderSession(path -> path.equals(AvelCorePrograms.PRELUDE) ? prelude : read(path), List.of(new AvelShaderSession.ImplicitImport(AvelCorePrograms.PRELUDE, null))).check(root);
        assertTrue(checked.isClean(), checked.problems()::toString);
        List<AvelShaderModule> modules = List.copyOf(checked.modules().values());
        List<String> entries = checked.modules().get(root).shaders().get(0).entries();
        for (AvelShaderTarget target : List.of(AvelShaderTarget.GLSL_330, AvelShaderTarget.GLSL_410, AvelShaderTarget.GLSL_450, AvelShaderTarget.VULKAN_450)) {
            Path targetDirectory = Files.createDirectories(directory.resolve(target.name()));
            List<Path> stages = new ArrayList<>();
            for (AvelEmittedShader shader : AvelShaderEmitter.emit(AvelShaderLinker.link(modules, entries, AvelShaderSpecialization.DEFAULTS), target, AvelTestPrelude.HOST_UNIFORMS)) {
                Path file = AvelShaderCompilers.write(targetDirectory, shader.reflection().entry(), shader);
                String error = AvelShaderCompilers.compile(file, target);
                assertNull(error, () -> target + " " + shader.reflection().entry() + ":\n" + error + AvelShaderCompilers.numbered(shader.text()));
                stages.add(file);
            }
            String error = AvelShaderCompilers.link(stages, target);
            assertNull(error, () -> target + ":\n" + error);
        }
    }

    private static AvelCoreProgram compile(AvelCoreProgram.Host host) {
        List<String> problems = new ArrayList<>();
        AvelCoreProgram program = AvelCorePrograms.compile(ID, AvelCoreProgramsTest::read, host, problems);
        assertNotNull(program, () -> host + ": " + problems);
        return program;
    }

    private static String resolveIncludes(String source) {
        String resolved = source.replace("#moj_import <light.glsl>\n", LEGACY_INCLUDES).replace("#moj_import <fog.glsl>\n", LEGACY_FOG);
        for (Map.Entry<String, String> include : PIPELINE_INCLUDES.entrySet()) resolved = resolved.replace("#include <" + include.getKey() + ">\n", include.getValue());
        return resolved;
    }

    private static String read(String path) {
        try (InputStream stream = AvelCoreProgramsTest.class.getResourceAsStream("/avelsl/core/" + path.substring(AvelCorePrograms.CORE_FOLDER.length()))) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}

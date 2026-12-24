package dev.elifian.avel.common.shader.emit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Compiles the emitted text of every sample entry with the reference compilers of {@link AvelShaderCompilers} and links the
 * stages of sample programs. Skipped when the tools are missing.
 */
final class AvelShaderCompilerValidationTest {
    private static final Map<AvelShaderTarget, Set<String>> UNSUPPORTED = Map.of(AvelShaderTarget.GLSL_330, Set.of(AvelShaderSamples.PARTICLES, AvelShaderSamples.TESS_CONTROL, AvelShaderSamples.TESS_EVALUATION, AvelShaderSamples.GATHER), AvelShaderTarget.GLSL_410, Set.of(AvelShaderSamples.PARTICLES), AvelShaderTarget.GLSL_450, Set.of(), AvelShaderTarget.VULKAN_450, Set.of());

    @TempDir
    Path directory;

    private Path write(String entry, AvelShaderTarget target, AvelEmittedShader shader) throws IOException {
        return AvelShaderCompilers.write(this.directory, target.name().toLowerCase(Locale.ROOT) + "_" + entry, shader);
    }

    @Test
    void everyEntryCompilesOnEveryTargetWithItsFeatures() throws IOException, InterruptedException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are required");
        List<String> failures = new ArrayList<>();
        int compiled = 0;
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            for (String entry : AvelShaderSamples.ENTRIES) {
                AvelLinkedShader linked = AvelShaderLinker.link(AvelShaderSamples.modules(), entry, AvelShaderSamples.specialization(target.isVulkan));
                boolean isSupported = AvelShaderEmitter.missingFeatures(linked, target).isEmpty();
                assertEquals(!UNSUPPORTED.get(target).contains(entry), isSupported, entry + " on " + target);
                if (!isSupported) continue;
                AvelEmittedShader shader = AvelShaderSamples.emit(entry, target);
                String error = AvelShaderCompilers.compile(this.write(entry, target, shader), target);
                compiled++;
                if (error != null) failures.add(entry + " on " + target + ":\n" + shader.sourceMap().annotate(error) + "\n" + AvelShaderCompilers.numbered(shader.text()));
            }
        }
        assertEquals(List.of(), failures);
        assertEquals(35, compiled);
    }

    @Test
    void stagesLinkThroughTheirInterpolants() throws IOException, InterruptedException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are required");
        List<String> failures = new ArrayList<>();
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            List<List<String>> programs = new ArrayList<>();
            programs.add(List.of(AvelShaderSamples.SCENE_VERTEX, AvelShaderSamples.SCENE_FRAGMENT));
            programs.add(List.of(AvelShaderSamples.SCENE_VERTEX, AvelShaderSamples.OUTLINE));
            if (target != AvelShaderTarget.GLSL_330) programs.add(List.of(AvelShaderSamples.TESS_CONTROL, AvelShaderSamples.TESS_EVALUATION));
            for (List<String> program : programs) {
                List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(AvelShaderSamples.link(program, target), target, AvelTestPrelude.HOST_UNIFORMS);
                List<Path> files = new ArrayList<>();
                for (int i = 0; i < program.size(); i++) files.add(this.write(program.get(i), target, emitted.get(i)));
                String error = AvelShaderCompilers.link(files, target);
                if (error != null) failures.add(target + " " + program + ": " + error);
            }
        }
        assertEquals(List.of(), failures);
    }
}

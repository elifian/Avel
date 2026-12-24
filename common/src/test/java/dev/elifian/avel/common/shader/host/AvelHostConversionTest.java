package dev.elifian.avel.common.shader.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelEmittedShader;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.emit.AvelShaderEmitter;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A pack reads every uniform whose AvelSL type differs from its block type; the emitted GLSL must declare the block type and convert each read. */
final class AvelHostConversionTest {
    @TempDir
    Path directory;

    private static String pack(List<AvelHostUniform> converted) {
        StringBuilder text = new StringBuilder("pass probe {\n    fragment {\n        float sum = 0.0;\n");
        for (AvelHostUniform uniform : converted) {
            if (uniform.type() == AvelHostUniform.Type.BOOL) text.append("        sum += ").append(uniform.name()).append(" ? 1.0 : 0.0;\n");
            else text.append("        sum += ").append(uniform.name()).append("[0][0];\n");
        }
        return text.append("        screen.color = vec4(sum);\n    }\n}\n").toString();
    }

    private static List<AvelHostUniform> converted() {
        return AvelHostPrelude.FRAME.stream().filter(AvelHostUniform::isConverted).toList();
    }

    @Test
    void everyConvertedUniformIsDeclaredAsStoredAndReadAsSeen() throws IOException, InterruptedException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are required");
        List<AvelHostUniform> converted = converted();
        assertTrue(converted.size() > 20, "flags and normalMatrix are converted");
        AvelShaderSession.Result result = new AvelShaderSession(path -> path.equals(AvelHostPrelude.PATH) ? AvelTestPrelude.text() : path.equals("pack.avsl") ? pack(converted) : null, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null))).check("pack.avsl");
        assertEquals(List.of(), result.problems());
        List<AvelShaderModule> modules = List.copyOf(result.modules().values());
        List<String> entries = result.pipeline().get(0).pass().entries();
        List<String> failures = new ArrayList<>();
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            List<AvelLinkedShader> program = AvelShaderLinker.link(modules, entries, AvelShaderSpecialization.DEFAULTS);
            AvelEmittedShader shader = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS).get(0);
            for (AvelHostUniform uniform : converted) {
                assertTrue(shader.text().contains(uniform.read(uniform.name())), target + " reads " + uniform.name());
                assertTrue(shader.text().contains(uniform.storage().slName() + " " + uniform.name() + ";"), target + " declares " + uniform.name() + " as " + uniform.storage());
            }
            String error = AvelShaderCompilers.compile(AvelShaderCompilers.write(this.directory, target + "_probe", shader), target);
            if (error != null) failures.add(target + ":\n" + shader.sourceMap().annotate(error) + "\n" + AvelShaderCompilers.numbered(shader.text()));
        }
        assertEquals(List.of(), failures);
    }
}

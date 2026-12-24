package dev.elifian.avel.common.shader.emit;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Runs the reference compiler on emitted text: glslangValidator, followed by spirv-val for Vulkan. Vulkan text compiles
 * under the relaxed rules ChaosLib sets for shaderc, which let host modules keep plain uniforms. Each call returns null on
 * success and the compiler log otherwise.
 */
public final class AvelShaderCompilers {
    private static final Map<Stage, String> EXTENSIONS = Map.of(Stage.VERTEX, "vert", Stage.TESS_CONTROL, "tesc", Stage.TESS_EVALUATION, "tese", Stage.GEOMETRY, "geom", Stage.FRAGMENT, "frag", Stage.COMPUTE, "comp");

    private AvelShaderCompilers() {
    }

    public static boolean isAvailable() {
        return onPath("glslangValidator") && onPath("spirv-val");
    }

    private static boolean onPath(String tool) {
        for (String entry : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            if (Files.isExecutable(Path.of(entry, tool))) return true;
        }
        return false;
    }

    /** Writes {@code shader} under {@code directory} with the extension the compilers take its stage from. */
    public static Path write(Path directory, String name, AvelEmittedShader shader) throws IOException {
        Path file = directory.resolve(name.replaceAll("[^A-Za-z0-9_.-]", "_") + "." + EXTENSIONS.get(shader.reflection().stage()));
        Files.writeString(file, shader.text(), StandardCharsets.UTF_8);
        return file;
    }

    /** Compiles one stage written by {@link #write}. */
    public static String compile(Path file, AvelShaderTarget target) throws IOException, InterruptedException {
        if (!target.isVulkan) return run(List.of("glslangValidator", file.toString()));
        Path spirv = Path.of(file + ".spv");
        String error = run(List.of("glslangValidator", "-V", "-R", "--auto-map-bindings", "--target-env", "vulkan1.2", "-o", spirv.toString(), file.toString()));
        return error != null ? error : run(List.of("spirv-val", "--target-env", "vulkan1.2", spirv.toString()));
    }

    /** Links the stages of one program, written into one directory by {@link #write}, which reports interface mismatches between them. */
    public static String link(List<Path> stages, AvelShaderTarget target) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("glslangValidator"));
        if (target.isVulkan) command.addAll(List.of("-V", "-R", "--auto-map-bindings", "--target-env", "vulkan1.2", "-o", stages.get(0).resolveSibling("linked.spv").toString()));
        command.add("-l");
        for (Path stage : stages) command.add(stage.toString());
        return run(command);
    }

    private static String run(List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(60, TimeUnit.SECONDS)) throw new IOException("Timed out: " + command);
        return process.exitValue() == 0 ? null : output;
    }

    /** The emitted text with line numbers, for failure messages. */
    public static String numbered(String text) {
        StringBuilder numbered = new StringBuilder();
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) numbered.append(i + 1).append(": ").append(lines[i]).append('\n');
        return numbered.toString();
    }
}

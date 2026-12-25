package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import java.util.List;

/** Thrown when a native pack can't form a frame graph; every problem names the file and line at fault. */
public final class AvelNativeGraphException extends RuntimeException {
    private final List<AvelShaderProblem> problems;

    public AvelNativeGraphException(List<AvelShaderProblem> problems) {
        super("Cannot build the frame graph:\n" + String.join("\n", problems.stream().map(AvelShaderProblem::toString).toList()));
        this.problems = List.copyOf(problems);
    }

    public List<AvelShaderProblem> problems() {
        return this.problems;
    }
}

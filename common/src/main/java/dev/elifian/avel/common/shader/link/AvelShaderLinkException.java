package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import java.util.List;

/** Thrown when checked modules cannot form a program for an entry: a missing declaration or implementation, or recursion. */
public final class AvelShaderLinkException extends RuntimeException {
    private final List<AvelShaderProblem> problems;

    public AvelShaderLinkException(String entry, List<AvelShaderProblem> problems) {
        super("Cannot link " + entry + ":\n" + String.join("\n", problems.stream().map(AvelShaderProblem::toString).toList()));
        this.problems = List.copyOf(problems);
    }

    public List<AvelShaderProblem> problems() {
        return this.problems;
    }
}

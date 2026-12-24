package dev.elifian.avel.common.graph;

import java.util.List;
import java.util.stream.Collectors;

/** Thrown when a pipeline does not compile; carries every problem found. */
public final class AvelGraphException extends RuntimeException {
    private final List<AvelGraphProblem> problems;

    public AvelGraphException(List<AvelGraphProblem> problems) {
        super(problems.stream().map(AvelGraphProblem::toString).collect(Collectors.joining("; ")));
        this.problems = List.copyOf(problems);
    }

    public List<AvelGraphProblem> problems() {
        return this.problems;
    }
}

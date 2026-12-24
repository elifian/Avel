package dev.elifian.avel.common.graph;

import java.util.List;

/** Pipeline after the applicable edits, and the edits that were skipped. */
public record AvelGraphEditResult(AvelGraphPipeline pipeline, List<AvelGraphEditProblem> problems) {
    public AvelGraphEditResult {
        problems = List.copyOf(problems);
    }
}

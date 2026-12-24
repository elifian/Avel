package dev.elifian.avel.common.graph;

/** Edit that was skipped, and why. */
public record AvelGraphEditProblem(AvelGraphEdit edit, Kind kind, String message) {
    public enum Kind {
        /** Refers to a node, resource or parameter the pipeline no longer has. */
        STALE,
        /** Lost to an edit of another owner on the same target. */
        CONFLICT,
        /** Would leave a pipeline that doesn't compile. */
        INVALID
    }
}

package dev.elifian.chaoslumen.common.api.pass;

import java.util.Objects;

/**
 * Where a mod pass runs: before or after one pack pass ({@code composite3}, {@code deferred}, {@code final}, …) or at
 * the start or end of a {@link LumenStage}. Stage points run even when the pack has no pass in the stage, so they
 * are the robust choice for pack-independent mod passes.
 *
 * @param stage   stage of the point
 * @param pass    pack pass name, {@code null} for the stage boundary itself
 * @param isAfter {@code true} = after the pass / at the end of the stage
 */
public record LumenPassPoint(LumenStage stage, String pass, boolean isAfter) {
    public LumenPassPoint {
        Objects.requireNonNull(stage, "stage");
    }

    /** Before pack pass {@code pass} of {@code stage}. */
    public static LumenPassPoint before(LumenStage stage, String pass) {
        return new LumenPassPoint(stage, Objects.requireNonNull(pass, "pass"), false);
    }

    /** After pack pass {@code pass} of {@code stage}. */
    public static LumenPassPoint after(LumenStage stage, String pass) {
        return new LumenPassPoint(stage, Objects.requireNonNull(pass, "pass"), true);
    }

    /** Before the first pass of {@code stage}. */
    public static LumenPassPoint stageStart(LumenStage stage) {
        return new LumenPassPoint(stage, null, false);
    }

    /** After the last pass of {@code stage}. */
    public static LumenPassPoint stageEnd(LumenStage stage) {
        return new LumenPassPoint(stage, null, true);
    }
}

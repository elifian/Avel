package dev.elifian.avel.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Objects;

/**
 * Position of a mod pass: before or after a named pack pass, or at a stage boundary. Stage boundaries still run when
 * the pack has no pass in that stage, so they are suitable for pack-independent effects.
 *
 * @param stage stage containing the position
 * @param pass pack pass name, or null for a stage boundary
 * @param isAfter true after a pass or at the end of a stage
 */
@ChaosApi.Since("0.1.0")
public record AvelPassPoint(AvelStage stage, String pass, boolean isAfter) {
    public AvelPassPoint {
        Objects.requireNonNull(stage, "stage");
    }

    /** Before a named pass in the stage. */
    public static AvelPassPoint before(AvelStage stage, String pass) {
        return new AvelPassPoint(stage, Objects.requireNonNull(pass, "pass"), false);
    }

    /** After a named pass in the stage. */
    public static AvelPassPoint after(AvelStage stage, String pass) {
        return new AvelPassPoint(stage, Objects.requireNonNull(pass, "pass"), true);
    }

    /** Before the stage's first pass. */
    public static AvelPassPoint stageStart(AvelStage stage) {
        return new AvelPassPoint(stage, null, false);
    }

    /** After the stage's last pass. */
    public static AvelPassPoint stageEnd(AvelStage stage) {
        return new AvelPassPoint(stage, null, true);
    }
}

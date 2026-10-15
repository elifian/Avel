package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Coarse stages of a pack frame in execution order; every pack pass belongs to one. */
@ChaosApi.Since("0.1.0")
public enum LumenStage {
    /** setup* passes, once after the pack loaded or the screen was resized. */
    SETUP,
    /** begin* passes at the start of every frame. */
    BEGIN,
    /** Shadow map rendering (shadow) and its compute passes. */
    SHADOW,
    /** shadowcomp* passes. */
    SHADOW_COMPUTE,
    /** prepare* passes, before any gbuffers geometry. */
    PREPARE,
    /** Opaque gbuffers geometry (pass name gbuffers). */
    GBUFFERS_OPAQUE,
    /** deferred* passes. */
    DEFERRED,
    /** Translucent gbuffers geometry (pass name gbuffers_translucent). */
    GBUFFERS_TRANSLUCENT,
    /** composite* passes. */
    COMPOSITE,
    /** final pass to the screen. */
    FINAL
}

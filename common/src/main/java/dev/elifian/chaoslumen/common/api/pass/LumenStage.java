package dev.elifian.chaoslumen.common.api.pass;

/** Coarse stages of a pack frame in execution order; every pack pass belongs to one. */
public enum LumenStage {
    /** {@code setup*} passes, once after the pack loaded or the screen was resized. */
    SETUP,
    /** {@code begin*} passes at the start of every frame. */
    BEGIN,
    /** Shadow map rendering ({@code shadow}) and its compute passes. */
    SHADOW,
    /** {@code shadowcomp*} passes. */
    SHADOW_COMPUTE,
    /** {@code prepare*} passes, before any gbuffers geometry. */
    PREPARE,
    /** Opaque gbuffers geometry (pass name {@code gbuffers}). */
    GBUFFERS_OPAQUE,
    /** {@code deferred*} passes. */
    DEFERRED,
    /** Translucent gbuffers geometry (pass name {@code gbuffers_translucent}). */
    GBUFFERS_TRANSLUCENT,
    /** {@code composite*} passes. */
    COMPOSITE,
    /** {@code final} pass to the screen. */
    FINAL
}

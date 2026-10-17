package dev.elifian.avel.common.api.decal;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** A decal returned by {@link AvelDecals#add}. */
@ChaosApi.Since("0.1.0")
public interface AvelDecalHandle {
    AvelDecal decal();

    /** Whether the decal still exists (also while it fades out). */
    boolean isAlive();

    /** Fades over {@link AvelDecal#fadeOutMillis()}; repeated calls are harmless. */
    void remove();
}

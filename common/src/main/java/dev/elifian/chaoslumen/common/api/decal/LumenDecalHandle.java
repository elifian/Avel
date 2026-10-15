package dev.elifian.chaoslumen.common.api.decal;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** A decal returned by {@link LumenDecals#add}. */
@ChaosApi.Since("0.1.0")
public interface LumenDecalHandle {
    LumenDecal decal();

    /** Whether the decal still exists (also while it fades out). */
    boolean isAlive();

    /** Fades over {@link LumenDecal#fadeOutMillis()}; repeated calls are harmless. */
    void remove();
}

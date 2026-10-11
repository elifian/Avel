package dev.elifian.chaoslumen.common.api.decal;

/** A decal returned by {@link LumenDecals#add}. */
public interface LumenDecalHandle {
    LumenDecal decal();

    /** Whether the decal still exists (also while it fades out). */
    boolean isAlive();

    /** Fades over {@link LumenDecal#fadeOutMillis()}; repeated calls are harmless. */
    void remove();
}

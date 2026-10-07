package dev.elifian.chaoslumen.common.api.decal;

/** A decal added with {@link LumenDecals#add}. */
public interface LumenDecalHandle {
    /** The decal as added. */
    LumenDecal decal();

    /** Whether the decal still exists (also while it fades out). */
    boolean isAlive();

    /** Fades the decal out over its {@link LumenDecal#fadeOutMillis()}; repeated calls are harmless. */
    void remove();
}

package dev.elifian.chaoslumen.common.api.decal;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Terrain decals supported by every pack. The first decal rebuilds the pack's programs in the background; later
 * changes update the camera-local decal grid without another rebuild.
 */
@ChaosApi.Since("0.1.0")
public interface LumenDecals {
    /** Decals that can exist at once. */
    int MAX_DECALS = 4096;

    /** Decals drawn per frame, nearest to the camera first. */
    int MAX_VISIBLE_DECALS = 1024;

    /** Adds an owned decal for the next frame. */
    LumenDecalHandle add(String owner, LumenDecal decal);

    /** Starts fading every decal owned by owner. */
    void clear(String owner);

    /** Number of live decals of all owners, fading ones included. */
    int count();
}

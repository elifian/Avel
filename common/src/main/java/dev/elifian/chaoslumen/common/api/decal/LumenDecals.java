package dev.elifian.chaoslumen.common.api.decal;

/**
 * Decals projected onto the terrain of any pack. The first decal registers ChaosLumen's decal injection (one pack
 * reload); from then on adding and removing decals costs no reload.
 *
 * <p>Decals near the camera are sorted into a grid of 4-block cells (96 x 48 x 96 blocks around the camera) uploaded
 * as a texture buffer whenever decals change or the camera crosses a cell; each terrain fragment only tests the
 * decals of its own cell. At most {@link #MAX_VISIBLE_DECALS} decals nearest to the camera are drawn, at most
 * {@link #MAX_DECALS} exist (adding more removes the oldest). Render thread only.</p>
 */
public interface LumenDecals {
    /** Decals that can exist at once. */
    int MAX_DECALS = 4096;

    /** Decals drawn per frame, nearest to the camera first. */
    int MAX_VISIBLE_DECALS = 1024;

    /** Adds a decal owned by {@code owner}; it shows from the next frame. */
    LumenDecalHandle add(String owner, LumenDecal decal);

    /** Fades out every decal of {@code owner}. */
    void clear(String owner);

    /** Number of live decals of all owners, fading ones included. */
    int count();
}

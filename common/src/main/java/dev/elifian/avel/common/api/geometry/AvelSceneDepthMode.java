package dev.elifian.avel.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** How the depth of a {@link AvelGeometrySource} reaches the pack's fullscreen passes. */
@ChaosApi.Since("0.1.0")
public enum AvelSceneDepthMode {
    /** Merged unless a fullscreen program of the pack reads the source's projection uniform and composes it itself. */
    AUTO,
    /** Merged into depthtex0/1, with far and the projection widened to the source's reach. */
    MERGED,
    /** Kept in the source's own depth buffer; fullscreen passes see vanilla depth, far and projection. */
    SEPARATE
}

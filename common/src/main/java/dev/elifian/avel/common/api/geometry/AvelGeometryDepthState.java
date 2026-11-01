package dev.elifian.avel.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Depth buffer of a {@link AvelGeometrySource} in the current frame.
 *
 * @param isDrawn something was drawn into it since the frame started
 * @param isMergedIntoScene fullscreen passes of this frame see it merged into scene depth
 * @param near near plane of the last projection drawn with, 0 before the first draw
 * @param far far plane of the last projection drawn with, 0 before the first draw
 */
@ChaosApi.Since("0.1.0")
public record AvelGeometryDepthState(boolean isDrawn, boolean isMergedIntoScene, float near, float far) {
}

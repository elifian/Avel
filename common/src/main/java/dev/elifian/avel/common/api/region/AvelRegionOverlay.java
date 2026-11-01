package dev.elifian.avel.common.api.region;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Draws over the finished frame of the pack: called once per frame on the render thread right after the final pass,
 * with the main target bound and holding the frame's colors. A callback that throws is unregistered and reported.
 */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface AvelRegionOverlay {
    void draw();
}

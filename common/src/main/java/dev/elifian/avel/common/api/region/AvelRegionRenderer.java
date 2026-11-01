package dev.elifian.avel.common.api.region;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Draws secondary worlds into the running frame. Called once per frame on the render thread, after the opaque
 * geometry of the main world and before deferred lighting. Wrap each nested level render in
 * AvelRegions.beginRegion and endRegion; a renderer that throws is unregistered and reported.
 */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface AvelRegionRenderer {
    void render(float partialTick);
}

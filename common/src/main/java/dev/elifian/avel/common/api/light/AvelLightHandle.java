package dev.elifian.avel.common.api.light;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** A light added through AvelLights; render thread only. */
@ChaosApi.Since("0.1.0")
public interface AvelLightHandle {
    /** Replaces the light, for example to move it or change its colour; takes effect from the next frame. */
    void update(AvelLight light);

    AvelLight light();

    void remove();

    /** Whether the light is still registered (not removed, owner entity still in the level). */
    boolean isAlive();
}

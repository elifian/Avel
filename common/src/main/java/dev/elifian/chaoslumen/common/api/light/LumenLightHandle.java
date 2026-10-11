package dev.elifian.chaoslumen.common.api.light;

/** A light added through LumenLights; render thread only. */
public interface LumenLightHandle {
    /** Replaces the light, for example to move it or change its colour; takes effect from the next frame. */
    void update(LumenLight light);

    LumenLight light();

    void remove();

    /** Whether the light is still registered (not removed, owner entity still in the level). */
    boolean isAlive();
}

package dev.elifian.chaoslumen.common.api.pass;

import dev.elifian.chaoslib.common.api.ChaosApi;

/** Render phases of a level frame in vanilla order. A phase may occur more than once per frame. */
@ChaosApi.Since("0.1.0")
public enum LumenPhase {
    /** Sky section: sky, sun, moon, stars. */
    SKY,
    /** Opaque and cut-out terrain. */
    TERRAIN_OPAQUE,
    ENTITIES,
    BLOCK_ENTITIES,
    /** Block breaking overlay and outline. */
    DESTROY_OVERLAY,
    /** Solid first-person hand. */
    HAND,
    /** Deferred passes after all opaque geometry. */
    DEFERRED,
    /** Translucent entity draws held back until after the deferred passes (separateEntityDraws). */
    ENTITIES_TRANSLUCENT,
    /** Translucent terrain and water. */
    TERRAIN_TRANSLUCENT,
    TRIPWIRE,
    PARTICLES,
    CLOUDS,
    /** Rain and snow. */
    WEATHER,
    WORLD_BORDER,
    /** Translucent first-person hand. */
    HAND_TRANSLUCENT,
    /** End of the level geometry; composite passes follow. */
    COMPOSITE,
    /** Composite and final passes to the screen. */
    FINAL
}

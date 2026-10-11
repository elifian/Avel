package dev.elifian.chaoslumen.common.api.pass;

/**
 * Render phases of a level frame in vanilla order. A phase may occur more than once per frame.
 */
public enum LumenPhase {
    /** Sky section: sky, sun, moon, stars. */
    SKY,
    /** Opaque and cut-out terrain. */
    TERRAIN_OPAQUE,
    /** Entities. */
    ENTITIES,
    /** Block entities. */
    BLOCK_ENTITIES,
    /** Block breaking overlay and outline. */
    DESTROY_OVERLAY,
    /** Solid first-person hand. */
    HAND,
    /** Deferred passes after all opaque geometry. */
    DEFERRED,
    /** Translucent entity draws held back until after the deferred passes ({@code separateEntityDraws}). */
    ENTITIES_TRANSLUCENT,
    /** Translucent terrain and water. */
    TERRAIN_TRANSLUCENT,
    /** Tripwire layer. */
    TRIPWIRE,
    /** Particles. */
    PARTICLES,
    /** Clouds. */
    CLOUDS,
    /** Rain and snow. */
    WEATHER,
    /** World border. */
    WORLD_BORDER,
    /** Translucent first-person hand. */
    HAND_TRANSLUCENT,
    /** End of the level geometry; composite passes follow. */
    COMPOSITE,
    /** Composite and final passes to the screen. */
    FINAL
}

package dev.elifian.chaoslumen.common.api.shader;

/**
 * Groups equivalent gbuffers programs across packs and renderers. Each family follows the pack's fallback chain.
 */
public enum LumenProgramFamily {
    /** Untextured, lit geometry (leashes, lightning, debug shapes). */
    BASIC,
    /** Line geometry (gbuffers_line: block outlines, hitboxes). */
    LINES,
    /** Textured, unlit geometry (particles without lighting, GUI-like world quads). */
    TEXTURED,
    /** Textured and lightmap-lit geometry that is not a block or an entity. */
    TEXTURED_LIT,
    /** Opaque and cut-out chunk terrain (gbuffers_terrain*). */
    TERRAIN,
    /** Block breaking overlay (gbuffers_damagedblock). */
    DAMAGED_BLOCK,
    /** Block-entity geometry (chests, signs, Create kinetic blocks, Botania tiles). */
    BLOCK,
    /** Translucent block-entity geometry. */
    BLOCK_TRANSLUCENT,
    /** Beacon beams. */
    BEACON_BEAM,
    /** Living and non-living entities. */
    ENTITIES,
    /** Translucent entities (ghosts, slimes). */
    ENTITIES_TRANSLUCENT,
    /** Entity glow outlines. */
    ENTITIES_GLOWING,
    /** Emissive entity layers such as spider eyes (gbuffers_spidereyes). */
    EYES,
    /** Enchantment glint on items and armour. */
    GLINT,
    /** Items rendered in world or in hand. */
    ITEM,
    /** First-person hand. */
    HAND,
    /** Particles. */
    PARTICLES,
    /** Water and translucent terrain. */
    WATER,
    /** Weather (rain, snow). */
    WEATHER,
    /** Sky geometry drawn with a texture. */
    SKY_TEXTURED,
    /** Sky geometry without a texture. */
    SKY_BASIC,
    /** Cloud geometry. */
    CLOUDS
}

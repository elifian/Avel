package dev.elifian.chaoslumen.common.api.shader;

/**
 * Pack program families: the kinds of world geometry a pack draws with its gbuffers programs. Every gbuffers program
 * belongs to exactly one family, so a family names the same geometry in every pack whichever renderer (vanilla,
 * Sodium/Embeddium, another mod) issued the draw. Mods route their own render types to a family with a
 * {@link LumenProgramProvider} and inject GLSL into all programs of a family with a {@link LumenInjectionProvider}.
 * Each family resolves through the pack's gbuffers fallback chain (for example {@link #BLOCK} →
 * {@code gbuffers_block} → {@code gbuffers_terrain} → …).
 */
public enum LumenProgramFamily {
    /** Untextured, lit geometry (leashes, lightning, debug shapes). */
    BASIC,
    /** Line geometry ({@code gbuffers_line}: block outlines, hitboxes). */
    LINES,
    /** Textured, unlit geometry (particles without lighting, GUI-like world quads). */
    TEXTURED,
    /** Textured and lightmap-lit geometry that is not a block or an entity. */
    TEXTURED_LIT,
    /** Opaque and cut-out chunk terrain ({@code gbuffers_terrain*}). */
    TERRAIN,
    /** Block breaking overlay ({@code gbuffers_damagedblock}). */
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
    /** Emissive entity layers such as spider eyes ({@code gbuffers_spidereyes}). */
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

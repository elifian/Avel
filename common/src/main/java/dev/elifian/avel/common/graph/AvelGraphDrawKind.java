package dev.elifian.avel.common.graph;

/** Kind of batch the host picks by render type inside a geometry class; a scene draw may give one its own shader. */
public enum AvelGraphDrawKind {
    /** Opaque entity models drawn among other classes, such as entities inside translucent entity batches. */
    ENTITY,
    TRANSLUCENT_ENTITY,
    /** Entities with the glowing outline effect. */
    GLOWING_ENTITY,
    /** Emissive entity layers such as spider eyes. */
    EYES,
    /** Enchantment glint on items and armour. */
    GLINT,
    /** Items rendered in the world. */
    ITEM,
    /** Block models drawn by entities and block entities, such as falling blocks. */
    SOLID_BLOCK,
    CUTOUT_BLOCK,
    CUTOUT_MIPPED_BLOCK,
    TRANSLUCENT_BLOCK,
    /** Translucent terrain-like batches drawn outside the terrain, such as fluids rendered by block entities. */
    WATER,
    BEACON_BEAM,
    /** Translucent items held in the hand. */
    TRANSLUCENT_HAND,
    /** Untextured geometry such as leashes and debug shapes. */
    BASIC,
    /** Textured, unlit geometry. */
    TEXTURED,
    /** Textured, lightmap-lit geometry that is neither a block nor an entity. */
    TEXTURED_LIT,
    /** Opaque particles drawn among translucent ones when all particles draw at one point. */
    OPAQUE_PARTICLE
}

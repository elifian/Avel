package dev.elifian.avel.common.graph;

/**
 * Class of scene geometry the host draws; declaration order is the order the host issues them within a segment.
 * A particle type draws in the earliest of OPAQUE_PARTICLES, EARLY_PARTICLES and PARTICLES that fits its kind and
 * that a live camera node draws: opaque types fit all three, translucent types the last two.
 */
public enum AvelGraphGeometry {
    SKY(AvelGraphAnchor.OPAQUE_TERRAIN),
    CELESTIAL(AvelGraphAnchor.OPAQUE_TERRAIN),
    /** Opaque layer of a mod geometry source (Distant Horizons LODs), which the host draws before vanilla's solid terrain. */
    FAR_TERRAIN(AvelGraphAnchor.OPAQUE_TERRAIN),
    TERRAIN_SOLID(AvelGraphAnchor.OPAQUE_TERRAIN),
    TERRAIN_CUTOUT_MIPPED(AvelGraphAnchor.OPAQUE_TERRAIN),
    TERRAIN_CUTOUT(AvelGraphAnchor.OPAQUE_TERRAIN),
    ENTITIES(AvelGraphAnchor.OPAQUE_OBJECTS),
    BLOCK_ENTITIES(AvelGraphAnchor.OPAQUE_OBJECTS),
    DESTROY_OVERLAY(AvelGraphAnchor.OPAQUE_OBJECTS),
    LINES(AvelGraphAnchor.OPAQUE_OBJECTS),
    /** Untextured batches Iris sends to gbuffers_basic: leashes and debug shapes. */
    BASIC(AvelGraphAnchor.OPAQUE_OBJECTS),
    OPAQUE_PARTICLES(AvelGraphAnchor.OPAQUE_OBJECTS),
    EARLY_PARTICLES(AvelGraphAnchor.OPAQUE_OBJECTS),
    HAND_SOLID(AvelGraphAnchor.HAND),
    TRANSLUCENT_ENTITIES(AvelGraphAnchor.TRANSLUCENT),
    /** Translucent layer of a mod geometry source, which the host draws before vanilla's translucent terrain. */
    FAR_WATER(AvelGraphAnchor.TRANSLUCENT),
    TERRAIN_TRANSLUCENT(AvelGraphAnchor.TRANSLUCENT),
    TRIPWIRE(AvelGraphAnchor.TRANSLUCENT),
    LIGHTNING(AvelGraphAnchor.TRANSLUCENT),
    PARTICLES(AvelGraphAnchor.TRANSLUCENT),
    CLOUDS(AvelGraphAnchor.TRANSLUCENT),
    WEATHER(AvelGraphAnchor.TRANSLUCENT),
    WORLD_BORDER(AvelGraphAnchor.TRANSLUCENT),
    HAND_TRANSLUCENT(AvelGraphAnchor.REST);

    private final AvelGraphAnchor anchor;

    AvelGraphGeometry(AvelGraphAnchor anchor) {
        this.anchor = anchor;
    }

    /**
     * Whether the class belongs to the translucent shadow segment, drawn after the depth without translucents is taken.
     * Only translucent terrain does: the host draws every entity, translucent ones included, before that copy.
     */
    public boolean isTranslucent() {
        return this == TERRAIN_TRANSLUCENT || this == TRIPWIRE;
    }

    /**
     * Whether the class holds mod geometry source layers. A node draws it only when it names it: {@code draws(default)}
     * leaves it out, and without such a node the source draws as terrain.
     */
    public boolean isFar() {
        return this == FAR_TERRAIN || this == FAR_WATER;
    }

    /** Segment in which the host issues this class for the main view. */
    public AvelGraphAnchor anchor() {
        return this.anchor;
    }
}

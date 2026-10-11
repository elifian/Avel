package dev.elifian.chaoslumen.common.api.pass;

/**
 * Orders translucent mod geometry relative to pack water and later translucent phases. Renderers within a layer use
 * descending sort keys.
 */
public enum LumenTranslucentLayer {
    /** After deferred and before translucent terrain: water and stained glass blend over this geometry. */
    BEFORE_WATER,
    /** Right after translucent terrain (water, ice, stained glass), before tripwire and particles. */
    AFTER_WATER,
    /** After every translucent world phase (particles, clouds, weather, world border), before translucent hands. */
    LAST
}

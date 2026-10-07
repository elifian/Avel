package dev.elifian.chaoslumen.common.api.pass;

/**
 * Ordered slots for translucent mod geometry in the gbuffers translucent stage, relative to the pack's water. Within a
 * layer, renderers draw in descending {@link LumenPhaseRenderer.Registration#sortKey()} (far to near when the key is
 * the camera distance), so a mod controls whether its glass, fluids or holograms sit behind or in front of water,
 * particles and other mods' translucents on any pack.
 */
public enum LumenTranslucentLayer {
    /** After deferred and before translucent terrain: water and stained glass blend over this geometry. */
    BEFORE_WATER,
    /** Right after translucent terrain (water, ice, stained glass), before tripwire and particles. */
    AFTER_WATER,
    /** After every translucent world phase (particles, clouds, weather, world border), before translucent hands. */
    LAST
}

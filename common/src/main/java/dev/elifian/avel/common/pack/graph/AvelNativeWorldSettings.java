package dev.elifian.avel.common.pack.graph;

/**
 * The {@code world { }} block of a native pack folded for one load: which vanilla sky and weather elements the host
 * draws and how it lights the world. Keys the block leaves out keep the {@link #DEFAULTS}, the host's values for classic packs.
 *
 * @param separateAo whether vertex ambient occlusion reaches the shaders apart from the vertex color
 * @param oldLighting whether the host shades block faces by direction, as vanilla does
 * @param separateEntityDraws whether entities draw apart from block entities and particles
 * @param sunPathRotation tilt of the sun and moon path in degrees
 */
public record AvelNativeWorldSettings(boolean sun, boolean moon, boolean stars, boolean sky, Clouds clouds, boolean weather, boolean weatherParticles, boolean dynamicHandLight, boolean vignette, boolean underwaterOverlay, boolean separateAo, boolean oldLighting, boolean separateEntityDraws, float sunPathRotation) {
    public static final AvelNativeWorldSettings DEFAULTS = new AvelNativeWorldSettings(true, true, true, true, Clouds.PLAYER, true, true, true, true, true, false, false, false, 0.0f);

    /** Cloud mode; {@code PLAYER} keeps the one in the player's video settings. */
    public enum Clouds {
        PLAYER,
        OFF,
        FAST,
        FANCY
    }
}

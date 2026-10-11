package dev.elifian.chaoslumen.common.api.control;

/**
 * Parts of the sky and atmosphere whose rendering a mod can take over with LumenElementControl, independently
 * of the pack and of each other.
 */
public enum LumenSkyElement {
    /**
     * The sky itself: vanilla's sky disc, sunrise/sunset fan and void disc, ChaosLumen's horizon box, and any other draw
     * issued during the sky section of the frame (custom sky renderers, mod mixins into renderSky) that is not
     * one of SUN, MOON or STARS.
     */
    SKY,
    SUN,
    MOON,
    STARS,
    CLOUDS,
    WEATHER;

    /** Whether the element is drawn during the sky section (composited at sky pixels in VANILLA/MOD mode). */
    public boolean isInSky() {
        return this != CLOUDS && this != WEATHER;
    }
}

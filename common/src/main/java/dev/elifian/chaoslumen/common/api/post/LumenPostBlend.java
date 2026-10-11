package dev.elifian.chaoslumen.common.api.post;

/** How the image a LumenPostEffect writes combines with the image below it, scaled by the effect's weight. */
public enum LumenPostBlend {
    /** The effect writes the complete new image; weight w gives mix(below, effect, w). */
    REPLACE,
    /** The effect writes light to add; weight w gives below + effect * w. */
    ADD,
    /** The effect writes a per-pixel factor; weight w gives below * mix(1, effect, w). */
    MULTIPLY
}

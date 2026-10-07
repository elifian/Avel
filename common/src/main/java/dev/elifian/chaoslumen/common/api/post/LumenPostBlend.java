package dev.elifian.chaoslumen.common.api.post;

/** How the image a {@link LumenPostEffect} writes combines with the image below it, scaled by the effect's weight. */
public enum LumenPostBlend {
    /** The effect writes the complete new image; weight {@code w} gives {@code mix(below, effect, w)}. */
    REPLACE,
    /** The effect writes light to add; weight {@code w} gives {@code below + effect * w}. */
    ADD,
    /** The effect writes a per-pixel factor; weight {@code w} gives {@code below * mix(1, effect, w)}. */
    MULTIPLY
}

package dev.elifian.chaoslumen.common.api.object;

import dev.elifian.chaoslumen.common.api.control.LumenOverride;

/**
 * A per-object look applied by {@link LumenObjectEffects} to every pack-shaded draw of one entity or block entity, in
 * the pack's own programs, so it survives every shader pack. Effects of different {@link Kind kinds} combine; of one
 * kind, the effect with the highest {@link LumenOverride#priority() priority} wins. The override's fade weight scales
 * the effect: glow strength, outline width and dissolve progress grow during the fade-in and shrink during the
 * fade-out, so {@code LumenOverride.fading(in, out)} animates a dissolve.
 */
public sealed interface LumenObjectEffect permits LumenObjectEffect.Glow, LumenObjectEffect.Outline,
        LumenObjectEffect.Dissolve {
    /** Which effect slot an effect occupies; an object shows at most one effect per kind. */
    enum Kind {
        /** Colour wash that makes the object self-lit. */
        GLOW,
        /** Coloured rim along the object's silhouette. */
        OUTLINE,
        /** Noise-driven disappearance with a glowing edge, also applied to the object's shadow. */
        DISSOLVE
    }

    /** Slot this effect occupies. */
    Kind kind();

    /**
     * Washes the object towards {@code rgb} and makes it self-lit (bloom on packs that store emission).
     *
     * @param rgb      colour as {@code 0xRRGGBB}
     * @param strength 0 (no glow) to 1 (fully the glow colour)
     */
    static Glow glow(int rgb, float strength) {
        return new Glow(red(rgb), green(rgb), blue(rgb), strength);
    }

    /**
     * Draws a coloured rim where the object's surface turns away from the camera.
     *
     * @param rgb   colour as {@code 0xRRGGBB}
     * @param width 0 (no rim) to 1 (the whole object); about 0.3 reads as an outline
     */
    static Outline outline(int rgb, float width) {
        return new Outline(red(rgb), green(rgb), blue(rgb), width);
    }

    /**
     * Removes the fraction {@code progress} of the object in a texture-space noise pattern; texels about to vanish
     * glow in {@code edgeRgb}.
     *
     * @param progress  0 (intact) to 1 (gone)
     * @param edgeRgb   colour of the burning edge as {@code 0xRRGGBB}
     * @param edgeWidth width of the edge band, 0 to 1 of the noise range
     */
    static Dissolve dissolve(float progress, int edgeRgb, float edgeWidth) {
        return new Dissolve(progress, red(edgeRgb), green(edgeRgb), blue(edgeRgb), edgeWidth);
    }

    private static float red(int rgb) {
        return channel(rgb, 16);
    }

    private static float green(int rgb) {
        return channel(rgb, 8);
    }

    private static float blue(int rgb) {
        return channel(rgb, 0);
    }

    private static float channel(int rgb, int shift) {
        return (rgb >> shift & 0xFF) / 255.0f;
    }

    private static float requireUnit(String name, float value) {
        if (!(value >= 0.0f && value <= 1.0f)) {
            throw new IllegalArgumentException(name + " must be in 0..1, was " + value);
        }
        return value;
    }

    /** Glow effect; colour components and strength in 0..1. */
    record Glow(float red, float green, float blue, float strength) implements LumenObjectEffect {
        /** Validates every component. */
        public Glow {
            requireUnit("red", red);
            requireUnit("green", green);
            requireUnit("blue", blue);
            requireUnit("strength", strength);
        }

        @Override
        public Kind kind() {
            return Kind.GLOW;
        }
    }

    /** Outline effect; colour components and rim width in 0..1. */
    record Outline(float red, float green, float blue, float width) implements LumenObjectEffect {
        /** Validates every component. */
        public Outline {
            requireUnit("red", red);
            requireUnit("green", green);
            requireUnit("blue", blue);
            requireUnit("width", width);
        }

        @Override
        public Kind kind() {
            return Kind.OUTLINE;
        }
    }

    /** Dissolve effect; progress, edge colour components and edge width in 0..1. */
    record Dissolve(float progress, float edgeRed, float edgeGreen, float edgeBlue, float edgeWidth)
            implements LumenObjectEffect {
        /** Validates every component. */
        public Dissolve {
            requireUnit("progress", progress);
            requireUnit("edgeRed", edgeRed);
            requireUnit("edgeGreen", edgeGreen);
            requireUnit("edgeBlue", edgeBlue);
            requireUnit("edgeWidth", edgeWidth);
        }

        @Override
        public Kind kind() {
            return Kind.DISSOLVE;
        }
    }
}

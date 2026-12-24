package dev.elifian.avel.common.graph;

/**
 * Separate color and alpha blend factors of one attachment. {@link #HOST} has no factors: a scene draw keeps the blend
 * of the host batch it draws, which differs per batch (opaque, glass, particles, glint).
 */
public record AvelGraphBlend(Factor sourceColor, Factor destinationColor, Factor sourceAlpha, Factor destinationAlpha) {
    public static final AvelGraphBlend HOST = new AvelGraphBlend(null, null, null, null);
    public static final AvelGraphBlend OFF = new AvelGraphBlend(Factor.ONE, Factor.ZERO, Factor.ONE, Factor.ZERO);
    public static final AvelGraphBlend ALPHA = new AvelGraphBlend(Factor.SRC_ALPHA, Factor.ONE_MINUS_SRC_ALPHA, Factor.ONE, Factor.ONE_MINUS_SRC_ALPHA);
    public static final AvelGraphBlend ADD = new AvelGraphBlend(Factor.ONE, Factor.ONE, Factor.ONE, Factor.ONE);

    public enum Factor {
        ZERO, ONE, SRC_COLOR, ONE_MINUS_SRC_COLOR, DST_COLOR, ONE_MINUS_DST_COLOR, SRC_ALPHA, ONE_MINUS_SRC_ALPHA, DST_ALPHA, ONE_MINUS_DST_ALPHA, SRC_ALPHA_SATURATE
    }

    /** Reports whether the attachment keeps part of its earlier contents; a host blend may, so it counts as enabled. */
    public boolean isEnabled() {
        return !equals(OFF);
    }

    public boolean isHost() {
        return equals(HOST);
    }
}

package dev.elifian.avel.common.graph;

/**
 * Resource access of a compiled step.
 *
 * @param resource index into {@link AvelFramePlan#resources()}
 * @param side which texture of a pair; always {@link Side#CURRENT} for other residencies
 * @param isMipmapped whether a mipmap step filled the levels of the contents read; without one only the base level
 *        holds them, and lower levels hold what the texture had before
 * @param binding name the step's program knows the resource by, see {@link AvelGraphAccess#binding()}
 */
public record AvelPlanAccess(int resource, AvelGraphUsage usage, int age, Side side, boolean isMipmapped, String binding) {
    public enum Side {
        /** The texture being read. */
        CURRENT,
        /** The other texture of a pair, written by ping-pong. */
        NEXT
    }
}

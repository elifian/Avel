package dev.elifian.avel.common.graph;

/** Work group count of a compute node. */
public sealed interface AvelGraphDispatch permits AvelGraphDispatch.Groups, AvelGraphDispatch.Scaled, AvelGraphDispatch.ShadowScaled, AvelGraphDispatch.Indirect {
    record Groups(int x, int y, int z) implements AvelGraphDispatch {
    }

    /** One invocation per pixel of the render size times the scale, rounded up to whole work groups. */
    record Scaled(float x, float y) implements AvelGraphDispatch {
    }

    /** One invocation per texel of the shadow map of a shadow view times the scale, rounded up to whole work groups. */
    record ShadowScaled(String view, float x, float y) implements AvelGraphDispatch {
    }

    /** Group counts read from buffer at byte offset; the node declares an {@link AvelGraphUsage#INDIRECT} access to it. */
    record Indirect(String buffer, long offset) implements AvelGraphDispatch {
    }
}

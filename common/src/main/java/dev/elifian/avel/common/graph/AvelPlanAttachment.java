package dev.elifian.avel.common.graph;

/** Render target of a draw step with its load and store actions. */
public record AvelPlanAttachment(AvelPlanAccess access, Load load, Store store, AvelGraphBlend blend) {
    public enum Load {
        /** Keeps earlier contents. */
        LOAD,
        /** Clears to the resource's clear value, merged into the draw instead of a separate clear step. */
        CLEAR,
        /** Earlier contents are undefined; the draw overwrites every pixel. */
        DONT_CARE
    }

    public enum Store {
        STORE,
        /** Nothing reads the contents after this step, in this frame or a later one. */
        DONT_CARE
    }
}

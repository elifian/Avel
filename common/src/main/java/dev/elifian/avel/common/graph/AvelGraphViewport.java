package dev.elifian.avel.common.graph;

/** Part of the attachments a fullscreen node covers: a scaled rectangle whose corner sits at a fraction of the size. */
public record AvelGraphViewport(float scale, float x, float y) {
    public static final AvelGraphViewport FULL = new AvelGraphViewport(1.0f, 0.0f, 0.0f);

    public boolean isFull() {
        return equals(FULL);
    }
}

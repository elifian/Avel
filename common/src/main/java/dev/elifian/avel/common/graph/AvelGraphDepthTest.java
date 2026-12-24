package dev.elifian.avel.common.graph;

/** Depth compare and write of a draw node. {@link #HOST} has no compare: a scene draw keeps the depth state of each host batch. */
public record AvelGraphDepthTest(Compare compare, boolean writes) {
    public static final AvelGraphDepthTest HOST = new AvelGraphDepthTest(null, false);
    public static final AvelGraphDepthTest OFF = new AvelGraphDepthTest(Compare.ALWAYS, false);
    public static final AvelGraphDepthTest TEST_ONLY = new AvelGraphDepthTest(Compare.LESS_EQUAL, false);

    public boolean isHost() {
        return equals(HOST);
    }

    public enum Compare {
        NEVER, LESS, EQUAL, LESS_EQUAL, GREATER, NOT_EQUAL, GREATER_EQUAL, ALWAYS
    }
}

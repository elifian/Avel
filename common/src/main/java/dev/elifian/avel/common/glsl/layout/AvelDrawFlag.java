package dev.elifian.avel.common.glsl.layout;

public enum AvelDrawFlag {
    UNLIT,
    OPAQUE_VERTEX_ALPHA;

    public static final int NO_FLAGS = 0;

    public int mask() {
        return 1 << ordinal();
    }
}

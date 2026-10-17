package dev.elifian.avel.common.runtime.draw;

public enum AvelDrawFlag {
    UNLIT;

    public int mask() {
        return 1 << ordinal();
    }
}

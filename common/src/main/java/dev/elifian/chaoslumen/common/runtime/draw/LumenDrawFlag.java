package dev.elifian.chaoslumen.common.runtime.draw;

public enum LumenDrawFlag {
    UNLIT;

    public int mask() {
        return 1 << ordinal();
    }
}

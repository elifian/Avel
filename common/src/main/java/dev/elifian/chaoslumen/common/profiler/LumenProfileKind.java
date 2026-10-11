package dev.elifian.chaoslumen.common.profiler;

public enum LumenProfileKind {
    FRAME(true),
    SHADOW(true),
    GROUP(true),
    PHASE(true),
    PASS(true),
    COMPUTE(true),
    EXTERNAL(true),
    UNIFORM_PROVIDER(false),
    CPU(false);

    private final boolean isGpuTimed;

    LumenProfileKind(boolean isGpuTimed) {
        this.isGpuTimed = isGpuTimed;
    }

    boolean isGpuTimed() {
        return this.isGpuTimed;
    }

    LumenProfileLabel label(String name) {
        return LumenProfileNames.label(this, name);
    }
}

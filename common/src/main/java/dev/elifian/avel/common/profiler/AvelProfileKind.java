package dev.elifian.avel.common.profiler;

public enum AvelProfileKind {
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

    AvelProfileKind(boolean isGpuTimed) {
        this.isGpuTimed = isGpuTimed;
    }

    boolean isGpuTimed() {
        return this.isGpuTimed;
    }

    AvelProfileLabel label(String name) {
        return AvelProfileNames.label(this, name);
    }
}

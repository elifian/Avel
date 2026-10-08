package dev.elifian.chaoslumen.common.profiler;

import java.util.Locale;

public enum LumenCpuWork {
    FRAME_SCHEDULER,
    FRAME_UNIFORMS,
    CUSTOM_UNIFORMS,
    UNIFORM_PROVIDERS,
    UNIFORM_UPLOAD,
    VANILLA_SHADER_BINDING,
    TERRAIN_PROGRAM_BINDING,
    TERRAIN_SETUP;

    String scopeName() {
        return name().toLowerCase(Locale.ROOT);
    }
}

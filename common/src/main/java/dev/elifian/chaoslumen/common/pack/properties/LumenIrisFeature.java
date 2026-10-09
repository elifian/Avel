package dev.elifian.chaoslumen.common.pack.properties;

import java.util.EnumSet;
import java.util.Set;

public enum LumenIrisFeature {
    SEPARATE_HARDWARE_SAMPLERS,
    HIGHER_SHADOWCOLOR,
    CUSTOM_IMAGES,
    COMPUTE_SHADERS,
    TESSELLATION_SHADERS,
    ENTITY_TRANSLUCENT,
    SSBO,
    PER_BUFFER_BLENDING;

    public static Set<LumenIrisFeature> all() {
        return EnumSet.allOf(LumenIrisFeature.class);
    }

    public static Set<LumenIrisFeature> independentOfGpu() {
        return EnumSet.of(SEPARATE_HARDWARE_SAMPLERS, HIGHER_SHADOWCOLOR, ENTITY_TRANSLUCENT);
    }

    static LumenIrisFeature named(String name) {
        for (LumenIrisFeature feature : values()) {
            if (feature.name().equals(name)) {
                return feature;
            }
        }
        return null;
    }
}

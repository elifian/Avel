package dev.elifian.chaoslumen.common.pack.properties;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

public enum LumenPackFeature {
    SEPARATE_HARDWARE_SAMPLERS,
    HIGHER_SHADOWCOLOR,
    CUSTOM_IMAGES,
    COMPUTE_SHADERS,
    TESSELLATION_SHADERS,
    ENTITY_TRANSLUCENT,
    REVERSED_CULLING,
    BLOCK_EMISSION_ATTRIBUTE,
    CAN_DISABLE_WEATHER,
    SSBO,
    PER_BUFFER_BLENDING;

    private static final String MISSPELLED_TESSELLATION = "TESSELATION_SHADERS";

    public static Set<LumenPackFeature> all() {
        return EnumSet.allOf(LumenPackFeature.class);
    }

    public static Set<LumenPackFeature> independentOfGpu() {
        return EnumSet.of(SEPARATE_HARDWARE_SAMPLERS, HIGHER_SHADOWCOLOR, ENTITY_TRANSLUCENT, REVERSED_CULLING,
                BLOCK_EMISSION_ATTRIBUTE, CAN_DISABLE_WEATHER);
    }

    static LumenPackFeature named(String name) {
        String upperName = name.toUpperCase(Locale.ROOT);
        if (upperName.equals(MISSPELLED_TESSELLATION)) {
            return TESSELLATION_SHADERS;
        }
        for (LumenPackFeature feature : values()) {
            if (feature.name().equals(upperName)) {
                return feature;
            }
        }
        return null;
    }
}

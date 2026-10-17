package dev.elifian.avel.common.pack.properties;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

public enum AvelPackFeature {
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

    public static Set<AvelPackFeature> all() {
        return EnumSet.allOf(AvelPackFeature.class);
    }

    public static Set<AvelPackFeature> independentOfGpu() {
        return EnumSet.of(SEPARATE_HARDWARE_SAMPLERS, HIGHER_SHADOWCOLOR, ENTITY_TRANSLUCENT, REVERSED_CULLING,
                BLOCK_EMISSION_ATTRIBUTE, CAN_DISABLE_WEATHER);
    }

    static AvelPackFeature named(String name) {
        String upperName = name.toUpperCase(Locale.ROOT);
        if (upperName.equals(MISSPELLED_TESSELLATION)) {
            return TESSELLATION_SHADERS;
        }
        for (AvelPackFeature feature : values()) {
            if (feature.name().equals(upperName)) {
                return feature;
            }
        }
        return null;
    }
}

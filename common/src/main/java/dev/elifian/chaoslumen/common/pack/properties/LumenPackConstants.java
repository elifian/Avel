package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record LumenPackConstants(Map<String, String> values) {
    public static final LumenPackConstants EMPTY = new LumenPackConstants(Map.of());

    private static final List<String> PIPELINE_SETTING_PREFIXES = List.of("colortex", "shadow", "depthtex", "gcolor",
            "gdepth", "gnormal", "composite", "gaux");
    private static final Set<String> PIPELINE_SETTING_NAMES = Set.of("noiseTextureResolution",
            "entityShadowDistanceMul", "sunPathRotation", "eyeBrightnessHalflife", "centerDepthHalflife",
            "wetnessHalflife", "drynessHalflife", "ambientOcclusionLevel");

    public String raw(String name) {
        return this.values.get(name);
    }

    public Map<String, String> pipelineSettings() {
        Map<String, String> settings = new HashMap<>();
        for (Map.Entry<String, String> constant : this.values.entrySet()) {
            if (isPipelineSetting(constant.getKey())) {
                settings.put(constant.getKey(), constant.getValue());
            }
        }
        return settings;
    }

    public int integer(String name, int fallback) {
        String value = this.values.get(name);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    public float number(String name, float fallback) {
        String value = this.values.get(name);
        if (value == null) {
            return fallback;
        }
        try {
            return LumenLiterals.parseGlslFloat(value.trim());
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    public boolean flag(String name, boolean fallback) {
        String value = this.values.get(name);
        return value == null ? fallback : LumenLiterals.isTrue(value);
    }

    private static boolean isPipelineSetting(String name) {
        if (PIPELINE_SETTING_NAMES.contains(name)) {
            return true;
        }
        for (String prefix : PIPELINE_SETTING_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}

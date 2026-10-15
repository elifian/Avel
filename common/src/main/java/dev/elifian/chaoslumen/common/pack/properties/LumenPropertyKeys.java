package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class LumenPropertyKeys {
    private static final Set<String> BOOLEAN_KEYS = Set.of("separateAo", "oldLighting", "voxelizeLightBlocks",
            "frustum.culling", "separateEntityDraws", "rain.depth", "beacon.beam.depth", "vignette",
            "underwaterOverlay", "weatherParticles", "shadow.enabled", "shadowTerrain", "shadowTranslucent",
            "shadowEntities",
            "shadowPlayer", "shadowBlockEntities", "shadowLightBlockEntities", "oldHandLight", "sun", "moon", "stars",
            "sky", "particles.before.deferred", "dhShadow.enabled", "dynamicHandLight");
    private static final String WEATHER_KEY = "weather";
    private static final int MAX_WEATHER_WORDS = 2;
    private static final Map<String, String> FIXED_VALUES = Map.of(
            "occlusion.culling", "true",
            "dhClouds", "off",
            "prepareBeforeShadow", "false",
            "skipAllRendering", "false",
            "backFace.solid", "false",
            "backFace.cutout", "false",
            "backFace.cutoutMipped", "false",
            "backFace.translucent", "false");
    private static final Set<String> ADDON_BOOLEAN_KEYS = ConcurrentHashMap.newKeySet();

    private LumenPropertyKeys() {
    }

    public static void registerAddonFlag(String key) {
        ADDON_BOOLEAN_KEYS.add(key);
    }

    public static void check(LumenPackProperties properties, List<String> diagnostics) {
        for (Map.Entry<String, String> entry : properties.raw().entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue().trim();
            String fixedValue = FIXED_VALUES.get(key);
            if (fixedValue != null) {
                if (!fixedValue.equalsIgnoreCase(value)) {
                    diagnostics.add("Unsupported: " + key + "=" + value + " (only " + fixedValue + " is implemented)");
                }
            } else if (key.equals(WEATHER_KEY)) {
                checkWeather(value, diagnostics);
            } else if (isBoolean(key) && !LumenLiterals.isBoolean(value)) {
                diagnostics.add(key + " must be true or false, got '" + value + "'");
            }
        }
    }

    private static void checkWeather(String value, List<String> diagnostics) {
        List<String> words = LumenPropertiesReader.splitWords(value);
        if (words.isEmpty() || words.size() > MAX_WEATHER_WORDS
                || !words.stream().allMatch(LumenLiterals::isBoolean)) {
            diagnostics.add(WEATHER_KEY + " must be one or two of true/false (rain, then particles), got '" + value
                    + "'");
        }
    }

    private static boolean isBoolean(String key) {
        return BOOLEAN_KEYS.contains(key) || ADDON_BOOLEAN_KEYS.contains(key);
    }
}

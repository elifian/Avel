package dev.elifian.chaoslumen.common.pack.properties;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

public final class LumenPackFeatures {
    private static final String UNSUPPORTED = "Unsupported: ";
    private static final String LIST_SEPARATOR = ", ";
    private static final String REQUIRED_FEATURES_KEY = "iris.features.required";
    private static final String OPTIONAL_FEATURES_KEY = "iris.features.optional";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private LumenPackFeatures() {
    }

    public static List<String> diagnose(LumenPackProperties properties) {
        List<String> diagnostics = new ArrayList<>();
        reportUnknownRequiredFeatures(diagnostics, properties);
        return List.copyOf(diagnostics);
    }

    public static Set<LumenPackFeature> missingRequiredFeatures(LumenPackProperties properties,
            Set<LumenPackFeature> supportedFeatures) {
        Set<LumenPackFeature> missingFeatures = EnumSet.noneOf(LumenPackFeature.class);
        for (String name : requiredFeatureNames(properties)) {
            LumenPackFeature feature = LumenPackFeature.named(name);
            if (feature != null && !supportedFeatures.contains(feature)) {
                missingFeatures.add(feature);
            }
        }
        return missingFeatures;
    }

    public static List<String> usableOptionalFeatures(LumenPackProperties properties,
            Set<LumenPackFeature> supportedFeatures) {
        List<String> usable = new ArrayList<>();
        for (String name : featureNames(properties, OPTIONAL_FEATURES_KEY)) {
            LumenPackFeature feature = LumenPackFeature.named(name);
            if (feature != null && supportedFeatures.contains(feature)) {
                usable.add(name);
            }
        }
        return usable;
    }

    private static void reportUnknownRequiredFeatures(List<String> diagnostics, LumenPackProperties properties) {
        Set<String> unknownFeatures = new TreeSet<>();
        for (String name : requiredFeatureNames(properties)) {
            if (LumenPackFeature.named(name) == null) {
                unknownFeatures.add(name);
            }
        }
        reportIfAny(diagnostics, "required features ", unknownFeatures);
    }

    private static List<String> requiredFeatureNames(LumenPackProperties properties) {
        return featureNames(properties, REQUIRED_FEATURES_KEY);
    }

    private static List<String> featureNames(LumenPackProperties properties, String key) {
        String names = properties.raw().get(key);
        if (names == null || names.isBlank()) {
            return List.of();
        }
        return List.of(WHITESPACE.split(names.trim()));
    }

    private static void reportIfAny(List<String> diagnostics, String message, Set<String> subjects) {
        if (!subjects.isEmpty()) {
            diagnostics.add(UNSUPPORTED + message + String.join(LIST_SEPARATOR, subjects));
        }
    }

}

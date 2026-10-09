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
    private static final String REQUIRED_IRIS_FEATURES_KEY = "iris.features.required";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private LumenPackFeatures() {
    }

    public static List<String> diagnose(LumenPackProperties properties) {
        List<String> diagnostics = new ArrayList<>();
        reportUnknownRequiredFeatures(diagnostics, properties);
        return List.copyOf(diagnostics);
    }

    public static Set<LumenIrisFeature> missingRequiredFeatures(LumenPackProperties properties,
            Set<LumenIrisFeature> supportedFeatures) {
        Set<LumenIrisFeature> missingFeatures = EnumSet.noneOf(LumenIrisFeature.class);
        for (String name : requiredFeatureNames(properties)) {
            LumenIrisFeature feature = LumenIrisFeature.named(name);
            if (feature != null && !supportedFeatures.contains(feature)) {
                missingFeatures.add(feature);
            }
        }
        return missingFeatures;
    }

    private static void reportUnknownRequiredFeatures(List<String> diagnostics, LumenPackProperties properties) {
        Set<String> unknownFeatures = new TreeSet<>();
        for (String name : requiredFeatureNames(properties)) {
            if (LumenIrisFeature.named(name) == null) {
                unknownFeatures.add(name);
            }
        }
        reportIfAny(diagnostics, "required Iris features ", unknownFeatures);
    }

    private static List<String> requiredFeatureNames(LumenPackProperties properties) {
        String required = properties.raw().get(REQUIRED_IRIS_FEATURES_KEY);
        if (required == null || required.isBlank()) {
            return List.of();
        }
        return List.of(WHITESPACE.split(required.trim()));
    }

    private static void reportIfAny(List<String> diagnostics, String message, Set<String> subjects) {
        if (!subjects.isEmpty()) {
            diagnostics.add(UNSUPPORTED + message + String.join(LIST_SEPARATOR, subjects));
        }
    }

}

package dev.elifian.avel.common.pack.properties;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class AvelPropertiesParser {
    private AvelPropertiesParser() {
    }

    public static Map<String, String> readEntries(String text) {
        return AvelPropertiesReader.readEntries(text);
    }

    public static List<String> splitWords(String value) {
        return AvelPropertiesReader.splitWords(value);
    }

    public static Map<String, Map<String, String>> flattenProfiles(Map<String, String> original) {
        return AvelProfileFlattener.flattenProfiles(original);
    }

    public static AvelPackProperties buildProperties(Map<String, String> original,
            Map<String, String> toggleConditions, Map<String, String> preprocessed,
            Map<String, String> dimensionEntries, Map<String, Map<String, String>> profiles,
            Predicate<String> isProgramEnabled, Set<String> disabledPrograms) {
        return AvelPackPropertiesBuilder.build(original, toggleConditions, preprocessed, dimensionEntries, profiles,
                isProgramEnabled, disabledPrograms);
    }
}

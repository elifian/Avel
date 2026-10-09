package dev.elifian.chaoslumen.common.pack.properties;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class LumenPropertiesParser {
    private LumenPropertiesParser() {
    }

    public static Map<String, String> readEntries(String text) {
        return LumenPropertiesReader.readEntries(text);
    }

    public static List<String> splitWords(String value) {
        return LumenPropertiesReader.splitWords(value);
    }

    public static Map<String, Map<String, String>> flattenProfiles(Map<String, String> original) {
        return LumenProfileFlattener.flattenProfiles(original);
    }

    public static LumenPackProperties buildProperties(Map<String, String> original,
            Map<String, String> toggleConditions, Map<String, String> preprocessed,
            Map<String, String> dimensionEntries, Map<String, Map<String, String>> profiles,
            Predicate<String> isProgramEnabled, Set<String> disabledPrograms) {
        return LumenPackPropertiesBuilder.build(original, toggleConditions, preprocessed, dimensionEntries, profiles,
                isProgramEnabled, disabledPrograms);
    }
}

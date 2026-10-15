package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextLines;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public record LumenOptionSelection(Map<String, LumenOption> options, String profile, Map<String, String> values,
        Set<String> disabledPrograms) {
    private static final String PROGRAM_PREFIX = "program.";
    private static final String TRUE = "true";
    private static final String FALSE = "false";
    private static final String ENABLED_MACRO_VALUE = "1";

    public static LumenOptionSelection select(Map<String, LumenOption> options,
            Map<String, Map<String, String>> profiles, String requestedProfile, Map<String, String> defaults,
            Map<String, String> userValues) {
        String profile = requestedProfile != null && profiles.containsKey(requestedProfile) ? requestedProfile : null;
        LumenOptionSelection selection = new LumenOptionSelection(withDefaults(options, defaults), profile,
                new LinkedHashMap<>(), new LinkedHashSet<>());
        if (profile != null) {
            selection.applyProfile(profiles.get(profile));
        }
        for (Map.Entry<String, String> entry : new TreeMap<>(userValues).entrySet()) {
            if (entry.getKey().startsWith(PROGRAM_PREFIX)) {
                if (FALSE.equals(entry.getValue())) {
                    selection.disabledPrograms.add(entry.getKey().substring(PROGRAM_PREFIX.length()));
                }
                continue;
            }
            selection.assignIfWellFormed(entry.getKey(), entry.getValue());
        }
        return selection;
    }

    public Map<String, String> propertyMacros(Map<String, String> environment) {
        Map<String, String> macros = new LinkedHashMap<>(environment);
        for (LumenOption option : this.options.values()) {
            String value = this.values.getOrDefault(option.name(), option.defaultValue());
            if (!option.isBoolean()) {
                macros.put(option.name(), value);
            } else if (value.equals(TRUE)) {
                macros.put(option.name(), ENABLED_MACRO_VALUE);
            }
        }
        return macros;
    }

    public LumenOptionSet toOptionSet() {
        return new LumenOptionSet(this.options, Collections.unmodifiableMap(this.values), this.profile);
    }

    private static Map<String, LumenOption> withDefaults(Map<String, LumenOption> options,
            Map<String, String> defaults) {
        if (defaults.isEmpty()) {
            return options;
        }
        Map<String, LumenOption> rebased = new LinkedHashMap<>(options);
        for (Map.Entry<String, String> entry : defaults.entrySet()) {
            LumenOption option = options.get(entry.getKey());
            if (option != null && option.accepts(entry.getValue())) {
                rebased.put(option.name(), new LumenOption(option.name(), option.kind(), option.type(),
                        entry.getValue(), option.allowed(), option.sourcePath()));
            }
        }
        return Collections.unmodifiableMap(rebased);
    }

    private void applyProfile(Map<String, String> profileEntries) {
        for (Map.Entry<String, String> entry : profileEntries.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith(PROGRAM_PREFIX)) {
                this.disabledPrograms.add(key.substring(PROGRAM_PREFIX.length()));
            } else {
                assignIfWellFormed(key, entry.getValue());
            }
        }
    }

    private void assignIfWellFormed(String name, String value) {
        LumenOption option = this.options.get(name);
        if (option == null || value == null) {
            return;
        }
        String trimmed = value.trim();
        boolean isWellFormed = option.isBoolean() ? isBooleanLiteral(trimmed) : isSingleValueToken(trimmed);
        if (isWellFormed) {
            this.values.put(name, trimmed);
        }
    }

    private static boolean isBooleanLiteral(String value) {
        return value.equals(TRUE) || value.equals(FALSE);
    }

    private static boolean isSingleValueToken(String value) {
        if (value.isEmpty()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!isValueCharacter(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValueCharacter(char character) {
        return LumenTextLines.isIdentifierPart(character) || character == '.' || character == '-' || character == '+';
    }
}

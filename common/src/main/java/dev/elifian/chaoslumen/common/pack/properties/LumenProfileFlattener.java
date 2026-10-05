package dev.elifian.chaoslumen.common.pack.properties;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class LumenProfileFlattener {
    private static final String PROFILE_PREFIX = "profile.";
    private static final char KEY_SEPARATOR = '.';
    private static final String DISABLED_MARKER = "!";
    private static final char EQUALS_ASSIGNMENT = '=';
    private static final char COLON_ASSIGNMENT = ':';
    private static final int NOT_FOUND = -1;
    private static final String ENABLED_VALUE = "true";
    private static final String DISABLED_VALUE = "false";

    private final Map<String, List<String>> entriesByProfile = new LinkedHashMap<>();
    private final Set<String> profilesBeingApplied = new HashSet<>();

    private LumenProfileFlattener(Map<String, String> original) {
        for (Map.Entry<String, String> entry : original.entrySet()) {
            if (isProfileKey(entry.getKey())) {
                String name = entry.getKey().substring(PROFILE_PREFIX.length());
                this.entriesByProfile.put(name, LumenPropertiesReader.splitWords(entry.getValue()));
            }
        }
    }

    static Map<String, Map<String, String>> flattenProfiles(Map<String, String> original) {
        return new LumenProfileFlattener(original).flattenAll();
    }

    static boolean hasProfilePrefix(String key) {
        return key.startsWith(PROFILE_PREFIX);
    }

    private static boolean isProfileKey(String key) {
        boolean hasName = key.length() > PROFILE_PREFIX.length();
        boolean isNested = key.indexOf(KEY_SEPARATOR, PROFILE_PREFIX.length()) >= 0;
        return key.startsWith(PROFILE_PREFIX) && hasName && !isNested;
    }

    private Map<String, Map<String, String>> flattenAll() {
        Map<String, Map<String, String>> profiles = new LinkedHashMap<>();
        for (String name : this.entriesByProfile.keySet()) {
            Map<String, String> settings = new LinkedHashMap<>();
            applyProfile(name, settings);
            profiles.put(name, Collections.unmodifiableMap(settings));
        }
        return Collections.unmodifiableMap(profiles);
    }

    private void applyProfile(String name, Map<String, String> settings) {
        boolean isReferenceCycle = !this.profilesBeingApplied.add(name);
        if (isReferenceCycle) {
            return;
        }
        for (String entry : this.entriesByProfile.get(name)) {
            applyEntry(entry, settings);
        }
        this.profilesBeingApplied.remove(name);
    }

    private void applyEntry(String entry, Map<String, String> settings) {
        if (entry.startsWith(PROFILE_PREFIX)) {
            applyReferencedProfile(entry.substring(PROFILE_PREFIX.length()), settings);
        } else if (entry.startsWith(DISABLED_MARKER)) {
            settings.put(entry.substring(DISABLED_MARKER.length()), DISABLED_VALUE);
        } else {
            applyAssignment(entry, settings);
        }
    }

    private void applyReferencedProfile(String name, Map<String, String> settings) {
        if (this.entriesByProfile.containsKey(name)) {
            applyProfile(name, settings);
        }
    }

    private static void applyAssignment(String entry, Map<String, String> settings) {
        int separator = indexOfAssignment(entry);
        boolean hasAssignedValue = separator > 0;
        if (hasAssignedValue) {
            settings.put(entry.substring(0, separator), entry.substring(separator + 1));
        } else {
            settings.put(entry, ENABLED_VALUE);
        }
    }

    private static int indexOfAssignment(String entry) {
        int equals = entry.indexOf(EQUALS_ASSIGNMENT);
        int colon = entry.indexOf(COLON_ASSIGNMENT);
        if (equals == NOT_FOUND) {
            return colon;
        }
        if (colon == NOT_FOUND) {
            return equals;
        }
        return Math.min(equals, colon);
    }
}

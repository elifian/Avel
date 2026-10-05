package dev.elifian.chaoslumen.common.pack.option;

import dev.elifian.chaoslumen.common.pack.properties.LumenPropertiesParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public final class LumenOptionStore {
    private static final String PROFILE_KEY = "chaoslumen.profile";
    private static final String SETTINGS_FILE_SUFFIX = ".txt";
    private static final String TEMPORARY_FILE_SUFFIX = ".tmp";

    public record SavedSettings(Map<String, String> values, String profile) {
        public static final SavedSettings EMPTY = new SavedSettings(Map.of(), null);
    }

    private LumenOptionStore() {
    }

    public static SavedSettings read(Path shaderpacksDirectory, String packName) throws IOException {
        Path file = settingsFile(shaderpacksDirectory, packName);
        if (!Files.isRegularFile(file)) {
            return SavedSettings.EMPTY;
        }
        Map<String, String> entries = LumenPropertiesParser.readEntries(Files.readString(file, StandardCharsets.UTF_8));
        Map<String, String> values = new TreeMap<>();
        String profile = null;
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue().trim();
            if (key.equals(PROFILE_KEY)) {
                profile = value.isEmpty() ? null : value;
            } else if (!key.isEmpty()) {
                values.put(key, value);
            }
        }
        return new SavedSettings(Collections.unmodifiableMap(values), profile);
    }

    public static void write(Path shaderpacksDirectory, String packName, Map<String, String> values, String profile)
            throws IOException {
        Files.createDirectories(shaderpacksDirectory);
        Path file = settingsFile(shaderpacksDirectory, packName);
        Path temporary = file.resolveSibling(file.getFileName() + TEMPORARY_FILE_SUFFIX);
        Files.writeString(temporary, settingsText(values, profile), StandardCharsets.UTF_8);
        replaceAtomically(temporary, file);
    }

    private static Path settingsFile(Path shaderpacksDirectory, String packName) {
        return shaderpacksDirectory.resolve(packName + SETTINGS_FILE_SUFFIX);
    }

    private static String settingsText(Map<String, String> values, String profile) {
        StringBuilder text = new StringBuilder();
        if (profile != null) {
            appendEntry(text, PROFILE_KEY, profile);
        }
        for (Map.Entry<String, String> entry : new TreeMap<>(values).entrySet()) {
            appendEntry(text, escape(entry.getKey()), entry.getValue());
        }
        return text.toString();
    }

    private static void appendEntry(StringBuilder text, String escapedKey, String value) {
        text.append(escapedKey).append('=').append(escape(value)).append('\n');
    }

    private static void replaceAtomically(Path temporary, Path file) throws IOException {
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isPropertiesSyntax(c, i == 0)) {
                escaped.append('\\');
            }
            if (c == '\n') {
                escaped.append("\\n");
            } else {
                escaped.append(c);
            }
        }
        return escaped.toString();
    }

    private static boolean isPropertiesSyntax(char c, boolean isFirstCharacter) {
        boolean isLeadingSpace = c == ' ' && isFirstCharacter;
        return c == '\\' || c == '=' || c == ':' || c == '#' || c == '!' || isLeadingSpace;
    }
}

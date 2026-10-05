package dev.elifian.chaoslumen.common.pack;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LumenPackKey {
    private static final String ZIP_EXTENSION = ".zip";
    private static final String INVALID_PATH_CHAR_REPLACEMENT = "_";
    private static final String NO_VERSION = "";
    private static final int SEPARATOR_LENGTH = 1;
    private static final Pattern SEPARATOR_THEN_VERSION_TO_END = Pattern.compile("[_\\- ]v?r?\\d+(\\.\\d+)*.*$");
    private static final Pattern INVALID_PATH_CHARS = Pattern.compile("[^a-z0-9._-]");

    private LumenPackKey() {
    }

    public static String of(String packFileName) {
        String name = lowercaseWithoutExtension(packFileName);
        String withoutVersion = SEPARATOR_THEN_VERSION_TO_END.matcher(name).replaceFirst("");
        boolean isNameOnlyVersion = withoutVersion.isEmpty();
        String baseName = isNameOnlyVersion ? name : withoutVersion;
        return INVALID_PATH_CHARS.matcher(baseName).replaceAll(INVALID_PATH_CHAR_REPLACEMENT);
    }

    public static String version(String packFileName) {
        String name = lowercaseWithoutExtension(packFileName);
        Matcher versionSuffix = SEPARATOR_THEN_VERSION_TO_END.matcher(name);
        boolean hasNameBeforeVersion = versionSuffix.find() && versionSuffix.start() > 0;
        return hasNameBeforeVersion ? name.substring(versionSuffix.start() + SEPARATOR_LENGTH) : NO_VERSION;
    }

    private static String lowercaseWithoutExtension(String packFileName) {
        String name = packFileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(ZIP_EXTENSION)) {
            name = name.substring(0, name.length() - ZIP_EXTENSION.length());
        }
        return name;
    }
}

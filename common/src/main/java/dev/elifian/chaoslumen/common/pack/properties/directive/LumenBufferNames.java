package dev.elifian.chaoslumen.common.pack.properties.directive;

import java.util.List;

final class LumenBufferNames {
    static final int UNKNOWN_BUFFER = -1;
    private static final String COLOR_TEXTURE_PREFIX = "colortex";
    private static final String SHADOW_COLOR_PREFIX = "shadowcolor";
    private static final int MAX_BUFFER_NUMBER_DIGITS = 2;
    private static final List<String> LEGACY_COLOR_BUFFER_NAMES = List.of("gcolor", "gdepth", "gnormal", "composite",
            "gaux1", "gaux2", "gaux3", "gaux4");

    private LumenBufferNames() {
    }

    static int passDirectiveBufferIndex(String name) {
        int legacyIndex = LEGACY_COLOR_BUFFER_NAMES.indexOf(name);
        if (isKnownBuffer(legacyIndex)) {
            return legacyIndex;
        }
        String bufferNumber = numberedBufferSuffix(name);
        return isShortBufferNumber(bufferNumber) ? Integer.parseInt(bufferNumber) : UNKNOWN_BUFFER;
    }

    static int mipmapDirectiveBufferIndex(String name) {
        int legacyIndex = LEGACY_COLOR_BUFFER_NAMES.indexOf(name);
        if (isKnownBuffer(legacyIndex)) {
            return legacyIndex;
        }
        if (!name.startsWith(COLOR_TEXTURE_PREFIX)) {
            return UNKNOWN_BUFFER;
        }
        try {
            return Integer.parseInt(name.substring(COLOR_TEXTURE_PREFIX.length()));
        } catch (NumberFormatException exception) {
            return UNKNOWN_BUFFER;
        }
    }

    private static boolean isKnownBuffer(int bufferIndex) {
        return bufferIndex != UNKNOWN_BUFFER;
    }

    private static String numberedBufferSuffix(String name) {
        if (name.startsWith(COLOR_TEXTURE_PREFIX)) {
            return name.substring(COLOR_TEXTURE_PREFIX.length());
        }
        if (name.startsWith(SHADOW_COLOR_PREFIX)) {
            return name.substring(SHADOW_COLOR_PREFIX.length());
        }
        return null;
    }

    private static boolean isShortBufferNumber(String bufferNumber) {
        if (bufferNumber == null || bufferNumber.isEmpty() || bufferNumber.length() > MAX_BUFFER_NUMBER_DIGITS) {
            return false;
        }
        for (int i = 0; i < bufferNumber.length(); i++) {
            if (!Character.isDigit(bufferNumber.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}

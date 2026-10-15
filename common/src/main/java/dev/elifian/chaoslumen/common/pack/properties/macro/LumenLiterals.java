package dev.elifian.chaoslumen.common.pack.properties.macro;

import java.util.Locale;

public final class LumenLiterals {
    private static final String TRUE = "true";
    private static final String FALSE = "false";
    private static final String GL_CONSTANT_PREFIX = "GL_";
    private static final int FLOAT_SUFFIX_LENGTH = 1;

    private LumenLiterals() {
    }

    public static boolean isTrue(String value) {
        return value.trim().equals(TRUE);
    }

    public static boolean isBoolean(String token) {
        return token.equals(TRUE) || token.equals(FALSE);
    }

    public static float parseGlslFloat(String text) {
        return Float.parseFloat(withoutFloatSuffix(text));
    }

    public static <E extends Enum<E>> E parseGlConstant(Class<E> constantType, String word) {
        try {
            return Enum.valueOf(constantType, withoutGlPrefix(word.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String withoutFloatSuffix(String text) {
        boolean hasFloatSuffix = text.endsWith("f") || text.endsWith("F");
        return hasFloatSuffix ? text.substring(0, text.length() - FLOAT_SUFFIX_LENGTH) : text;
    }

    private static String withoutGlPrefix(String name) {
        return name.startsWith(GL_CONSTANT_PREFIX) ? name.substring(GL_CONSTANT_PREFIX.length()) : name;
    }
}

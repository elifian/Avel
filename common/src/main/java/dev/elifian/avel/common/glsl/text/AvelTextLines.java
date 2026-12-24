package dev.elifian.avel.common.glsl.text;

import java.util.ArrayList;
import java.util.List;

public final class AvelTextLines {
    private AvelTextLines() {
    }

    public static List<String> split(String text) {
        List<String> lines = new ArrayList<>();
        int lineStart = 0;
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c != '\n' && c != '\r') continue;
            lines.add(text.substring(lineStart, i));
            boolean isWindowsLineEnd = c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n';
            if (isWindowsLineEnd) i++;
            lineStart = i + 1;
        }
        if (lineStart < length) lines.add(text.substring(lineStart));
        return lines;
    }

    public static boolean isIdentifierStart(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
    }

    public static boolean isIdentifierPart(char c) {
        return isIdentifierStart(c) || c >= '0' && c <= '9';
    }

    public static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\f' || c == '\u000B';
    }

    public static int skipSpaces(String text, int index) {
        while (index < text.length() && isSpace(text.charAt(index))) index++;
        return index;
    }

    public static int skipIdentifier(String text, int index) {
        while (index < text.length() && isIdentifierPart(text.charAt(index))) index++;
        return index;
    }

    /**
     * Counts the places text names an identifier as a whole word, as a regex {@code \b} would delimit it, up to limit;
     * a literal search, many times faster than such a regex on shader-sized text.
     */
    public static int countWord(String text, String identifier, int limit) {
        int count = 0;
        for (int at = text.indexOf(identifier); at >= 0 && count < limit; at = text.indexOf(identifier, at + identifier.length())) {
            int end = at + identifier.length();
            boolean isWholeWord = (at == 0 || !isIdentifierPart(text.charAt(at - 1))) && (end == text.length() || !isIdentifierPart(text.charAt(end)));
            if (isWholeWord) count++;
        }
        return count;
    }
}

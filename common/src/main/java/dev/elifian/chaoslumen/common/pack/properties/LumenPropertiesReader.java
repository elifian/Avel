package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextCursor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class LumenPropertiesReader {
    private static final char HASH_COMMENT_MARKER = '#';
    private static final char EXCLAMATION_COMMENT_MARKER = '!';
    private static final char EQUALS_SEPARATOR = '=';
    private static final char COLON_SEPARATOR = ':';
    private static final char ESCAPE = '\\';
    private static final char UNICODE_ESCAPE = 'u';
    private static final int UNICODE_DIGIT_COUNT = 4;
    private static final int HEX_RADIX = 16;
    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");

    private LumenPropertiesReader() {
    }

    static Map<String, String> readEntries(String text) {
        Map<String, String> entries = new LinkedHashMap<>();
        for (String line : LumenPropertiesPreprocessor.logicalLines(text)) {
            if (!isBlankOrComment(line)) {
                readEntry(new LumenTextCursor(line), entries);
            }
        }
        return entries;
    }

    static List<String> splitWords(String value) {
        List<String> words = new ArrayList<>();
        for (String word : WHITESPACE_RUN.split(value.trim())) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    private static boolean isBlankOrComment(String line) {
        if (line.isEmpty()) {
            return true;
        }
        char first = line.charAt(0);
        return first == HASH_COMMENT_MARKER || first == EXCLAMATION_COMMENT_MARKER;
    }

    private static void readEntry(LumenTextCursor line, Map<String, String> entries) {
        String key = readKey(line);
        skipKeyValueSeparator(line);
        String value = readValue(line);
        entries.put(key, value);
    }

    private static String readKey(LumenTextCursor line) {
        StringBuilder key = new StringBuilder();
        while (!line.isAtEnd() && !isKeyTerminator(line.current())) {
            appendNextCharacter(line, key);
        }
        return key.toString();
    }

    private static boolean isKeyTerminator(char character) {
        return isSeparator(character) || Character.isWhitespace(character);
    }

    private static boolean isSeparator(char character) {
        return character == EQUALS_SEPARATOR || character == COLON_SEPARATOR;
    }

    private static void skipKeyValueSeparator(LumenTextCursor line) {
        skipWhitespace(line);
        if (!line.isAtEnd() && isSeparator(line.current())) {
            line.advance();
            skipWhitespace(line);
        }
    }

    private static void skipWhitespace(LumenTextCursor line) {
        while (!line.isAtEnd() && Character.isWhitespace(line.current())) {
            line.advance();
        }
    }

    private static String readValue(LumenTextCursor line) {
        StringBuilder value = new StringBuilder(line.text().length() - line.position());
        while (!line.isAtEnd()) {
            appendNextCharacter(line, value);
        }
        return value.toString();
    }

    private static void appendNextCharacter(LumenTextCursor line, StringBuilder out) {
        if (isAtEscapeSequence(line)) {
            line.advance();
            appendEscapedCharacter(line, out);
            return;
        }
        out.append(line.current());
        line.advance();
    }

    private static boolean isAtEscapeSequence(LumenTextCursor line) {
        boolean hasEscapedCharacter = line.position() + 1 < line.text().length();
        return line.isAt(ESCAPE) && hasEscapedCharacter;
    }

    private static void appendEscapedCharacter(LumenTextCursor line, StringBuilder out) {
        char escaped = line.current();
        if (escaped == UNICODE_ESCAPE && tryAppendUnicodeCharacter(line, out)) {
            return;
        }
        out.append(translateEscape(escaped));
        line.advance();
    }

    private static boolean tryAppendUnicodeCharacter(LumenTextCursor line, StringBuilder out) {
        int digitsStart = line.position() + 1;
        int digitsEnd = digitsStart + UNICODE_DIGIT_COUNT;
        if (digitsEnd > line.text().length()) {
            return false;
        }
        try {
            out.append((char) Integer.parseInt(line.text().substring(digitsStart, digitsEnd), HEX_RADIX));
        } catch (NumberFormatException malformedEscapeKeepsLetter) {
            return false;
        }
        line.moveTo(digitsEnd);
        return true;
    }

    private static char translateEscape(char escaped) {
        return switch (escaped) {
            case 't' -> '\t';
            case 'n' -> '\n';
            case 'r' -> '\r';
            case 'f' -> '\f';
            default -> escaped;
        };
    }
}

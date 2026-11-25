package dev.elifian.avel.common.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Parses hand-edited JSON5: comments, unquoted keys, single quotes, trailing commas, hex and {@code _} in numbers. Errors are {@link IllegalArgumentException}s naming the offset. */
final class AvelJson5Reader {
    private final String text;
    private int index;

    private AvelJson5Reader(String text) {
        this.text = text;
    }

    static Map<String, Object> parse(String text) {
        AvelJson5Reader parser = new AvelJson5Reader(text);
        Map<String, Object> values = parser.object();
        parser.skip();
        if (parser.index < text.length()) throw parser.failure("unexpected trailing content");
        return values;
    }

    private Map<String, Object> object() {
        expect('{');
        Map<String, Object> values = new LinkedHashMap<>();
        if (consume('}')) return values;
        while (true) {
            String key = key();
            expect(':');
            values.put(key, value());
            if (consume('}')) return values;
            expect(',');
            if (consume('}')) return values;
        }
    }

    private List<Object> array() {
        expect('[');
        List<Object> values = new ArrayList<>();
        if (consume(']')) return values;
        while (true) {
            values.add(value());
            if (consume(']')) return values;
            expect(',');
            if (consume(']')) return values;
        }
    }

    private String key() {
        skip();
        char character = peek();
        if (character == '"' || character == '\'') return string();
        int start = index;
        while (index < text.length() && identifier(text.charAt(index))) index++;
        if (start == index) throw failure("expected a key");
        return text.substring(start, index);
    }

    private Object value() {
        skip();
        char character = peek();
        if (character == '{') return object();
        if (character == '[') return array();
        if (character == '"' || character == '\'') return string();
        return literal();
    }

    private Object literal() {
        int start = index;
        while (index < text.length() && literal(text.charAt(index))) index++;
        String token = text.substring(start, index).replace("_", "");
        if (token.isEmpty()) throw failure("expected a value");
        return switch (token) {
            case "true" -> Boolean.TRUE;
            case "false" -> Boolean.FALSE;
            case "null" -> null;
            default -> number(token, start);
        };
    }

    private Object number(String token, int start) {
        boolean negative = token.startsWith("-");
        String body = negative || token.startsWith("+") ? token.substring(1) : token;
        try {
            if (body.startsWith("0x") || body.startsWith("0X")) {
                long value = Long.parseUnsignedLong(body.substring(2), 16);
                return negative ? -value : value;
            }
            if (body.equals("Infinity")) return negative ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
            if (body.equals("NaN")) return Double.NaN;
            try {
                return Long.parseLong(token);
            } catch (NumberFormatException exception) {
                return Double.parseDouble(token);
            }
        } catch (NumberFormatException exception) {
            index = start;
            throw failure("expected a value");
        }
    }

    private String string() {
        char quote = text.charAt(index++);
        StringBuilder value = new StringBuilder();
        while (index < text.length()) {
            char character = text.charAt(index++);
            if (character == quote) return value.toString();
            if (character != '\\') {
                value.append(character);
                continue;
            }
            if (index >= text.length()) break;
            char escape = text.charAt(index++);
            switch (escape) {
                case 'b' -> value.append('\b');
                case 'f' -> value.append('\f');
                case 'n' -> value.append('\n');
                case 'r' -> value.append('\r');
                case 't' -> value.append('\t');
                case 'u' -> value.append(unicode());
                default -> value.append(escape);
            }
        }
        throw failure("unterminated string");
    }

    private char unicode() {
        if (index + 4 > text.length()) throw failure("expected four hex digits");
        int code = 0;
        for (int end = index + 4; index < end; index++) {
            int digit = Character.digit(text.charAt(index), 16);
            if (digit < 0) throw failure("expected four hex digits");
            code = code * 16 + digit;
        }
        return (char) code;
    }

    private boolean consume(char expected) {
        skip();
        if (index < text.length() && text.charAt(index) == expected) {
            index++;
            return true;
        }
        return false;
    }

    private void expect(char expected) {
        if (!consume(expected)) throw failure("expected '" + expected + "'");
    }

    private char peek() {
        if (index >= text.length()) throw failure("unexpected end of input");
        return text.charAt(index);
    }

    private void skip() {
        while (index < text.length()) {
            char character = text.charAt(index);
            if (Character.isWhitespace(character)) {
                index++;
            } else if (character == '/' && index + 1 < text.length() && text.charAt(index + 1) == '/') {
                int newline = text.indexOf('\n', index);
                index = newline < 0 ? text.length() : newline + 1;
            } else if (character == '/' && index + 1 < text.length() && text.charAt(index + 1) == '*') {
                int close = text.indexOf("*/", index + 2);
                if (close < 0) throw failure("unterminated comment");
                index = close + 2;
            } else {
                return;
            }
        }
    }

    private IllegalArgumentException failure(String message) {
        return new IllegalArgumentException(message + " at offset " + index);
    }

    private static boolean identifier(char character) {
        return Character.isLetterOrDigit(character) || character == '_' || character == '$';
    }

    private static boolean literal(char character) {
        return Character.isLetterOrDigit(character) || character == '.' || character == '+' || character == '-' || character == '_';
    }
}

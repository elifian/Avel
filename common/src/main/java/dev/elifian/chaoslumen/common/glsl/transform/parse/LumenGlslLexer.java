package dev.elifian.chaoslumen.common.glsl.transform.parse;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

public final class LumenGlslLexer {
    public enum Kind {
        IDENTIFIER,
        NUMBER,
        STRING,
        COMMENT,
        PREPROCESSOR,
        WHITESPACE,
        PUNCTUATION,
        END_OF_SOURCE
    }

    public record Token(Kind kind, String text) {
        public boolean isPunctuation(String punctuation) {
            return this.kind == Kind.PUNCTUATION && this.text.equals(punctuation);
        }

        public boolean isIdentifier(String identifier) {
            return this.kind == Kind.IDENTIFIER && this.text.equals(identifier);
        }

        public boolean isTrivia() {
            return this.kind == Kind.WHITESPACE || this.kind == Kind.COMMENT || this.kind == Kind.PREPROCESSOR;
        }
    }

    private static final List<String> MULTI_CHARACTER_OPERATORS_LONGEST_FIRST = List.of(
            "<<=", ">>=", "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "^^", "++", "--", "+=", "-=", "*=", "/=",
            "%=", "&=", "|=", "^=");
    private static final int SINGLE_CHARACTER_OPERATOR_LENGTH = 1;
    private static final char PREPROCESSOR_MARK = '#';
    private static final String LINE_COMMENT_START = "//";
    private static final String BLOCK_COMMENT_START = "/*";
    private static final String BLOCK_COMMENT_END = "*/";
    private static final char STRING_QUOTE = '"';
    private static final char ESCAPE_CHARACTER = '\\';
    private static final int ESCAPE_SEQUENCE_LENGTH = 2;
    private static final char LINE_CONTINUATION = '\\';
    private static final char NEWLINE = '\n';
    private static final char CARRIAGE_RETURN = '\r';
    private static final char DECIMAL_POINT = '.';
    private static final String HEXADECIMAL_PREFIX_LOWER = "0x";
    private static final String HEXADECIMAL_PREFIX_UPPER = "0X";
    private static final int HEXADECIMAL_RADIX = 16;
    private static final int ESTIMATED_CHARACTERS_PER_TOKEN = 3;
    private static final int EXTRA_TOKEN_CAPACITY = 16;

    private final String source;
    private final List<Token> tokens;
    private int position;

    private LumenGlslLexer(String source) {
        this.source = source;
        this.tokens = new ArrayList<>(source.length() / ESTIMATED_CHARACTERS_PER_TOKEN + EXTRA_TOKEN_CAPACITY);
    }

    public static List<Token> tokenize(String source) {
        return new LumenGlslLexer(source).readAllTokens();
    }

    public static int nextSignificant(List<Token> tokens, int from) {
        int endOfSource = tokens.size() - 1;
        int index = from;
        while (index < endOfSource && tokens.get(index).isTrivia()) {
            index++;
        }
        return index;
    }

    public static int matchingClose(List<Token> tokens, int openIndex) {
        String opener = tokens.get(openIndex).text();
        String closer = closingBracketFor(opener);
        int endOfSource = tokens.size() - 1;
        int depth = 0;
        for (int i = openIndex; i < endOfSource; i++) {
            Token token = tokens.get(i);
            if (token.isPunctuation(opener)) {
                depth++;
            } else if (token.isPunctuation(closer)) {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return endOfSource;
    }

    public static String text(List<Token> tokens, int from, int to) {
        StringBuilder text = new StringBuilder();
        for (int i = from; i < to; i++) {
            text.append(tokens.get(i).text());
        }
        return text.toString();
    }

    private static String closingBracketFor(String opener) {
        return switch (opener) {
            case "(" -> ")";
            case "[" -> "]";
            case "{" -> "}";
            default -> throw new IllegalArgumentException("Not an opening bracket: " + opener);
        };
    }

    private List<Token> readAllTokens() {
        while (this.position < this.source.length()) {
            int start = this.position;
            Kind kind = scanToken();
            this.tokens.add(new Token(kind, this.source.substring(start, this.position)));
        }
        this.tokens.add(new Token(Kind.END_OF_SOURCE, ""));
        return this.tokens;
    }

    private Kind scanToken() {
        char current = this.source.charAt(this.position);
        if (current == PREPROCESSOR_MARK && isFirstOnItsLine(this.position)) {
            this.position = preprocessorLineEnd(this.position);
            return Kind.PREPROCESSOR;
        }
        if (isCommentStart()) {
            this.position = commentEnd(this.position);
            return Kind.COMMENT;
        }
        if (current == STRING_QUOTE) {
            this.position = stringEnd(this.position);
            return Kind.STRING;
        }
        if (Character.isWhitespace(current)) {
            skipWhile(Character::isWhitespace);
            return Kind.WHITESPACE;
        }
        if (isIdentifierStart(current)) {
            skipWhile(LumenGlslLexer::isIdentifierPart);
            return Kind.IDENTIFIER;
        }
        if (isNumberStart()) {
            scanNumber();
            return Kind.NUMBER;
        }
        this.position += operatorLength();
        return Kind.PUNCTUATION;
    }

    private boolean isFirstOnItsLine(int index) {
        for (int i = index - 1; i >= 0; i--) {
            char previous = this.source.charAt(i);
            if (previous == NEWLINE) {
                return true;
            }
            if (!isIndentation(previous)) {
                return false;
            }
        }
        return true;
    }

    private int preprocessorLineEnd(int directiveStart) {
        int index = directiveStart;
        while (index < this.source.length()) {
            if (this.source.charAt(index) == NEWLINE) {
                if (!isContinuedOnNextLine(index)) {
                    return index;
                }
                index++;
            } else if (this.source.startsWith(BLOCK_COMMENT_START, index)) {
                index = blockCommentEnd(index);
            } else if (this.source.startsWith(LINE_COMMENT_START, index)) {
                return lineEnd(index);
            } else {
                index++;
            }
        }
        return this.source.length();
    }

    private boolean isContinuedOnNextLine(int newlineIndex) {
        int lastCharacter = newlineIndex - 1;
        if (isCharacterAt(lastCharacter, CARRIAGE_RETURN)) {
            lastCharacter--;
        }
        return isCharacterAt(lastCharacter, LINE_CONTINUATION);
    }

    private boolean isCommentStart() {
        return this.source.startsWith(LINE_COMMENT_START, this.position)
                || this.source.startsWith(BLOCK_COMMENT_START, this.position);
    }

    private int commentEnd(int commentStart) {
        if (this.source.startsWith(LINE_COMMENT_START, commentStart)) {
            return lineEnd(commentStart);
        }
        return blockCommentEnd(commentStart);
    }

    private int lineEnd(int from) {
        int newline = this.source.indexOf(NEWLINE, from);
        if (newline < 0) {
            return this.source.length();
        }
        boolean endsWithCarriageReturn = newline > from && this.source.charAt(newline - 1) == CARRIAGE_RETURN;
        if (endsWithCarriageReturn) {
            return newline - 1;
        }
        return newline;
    }

    private int blockCommentEnd(int commentStart) {
        int terminator = this.source.indexOf(BLOCK_COMMENT_END, commentStart + BLOCK_COMMENT_START.length());
        if (terminator < 0) {
            return this.source.length();
        }
        return terminator + BLOCK_COMMENT_END.length();
    }

    private int stringEnd(int openingQuote) {
        int index = openingQuote + 1;
        while (index < this.source.length()) {
            char current = this.source.charAt(index);
            if (current == ESCAPE_CHARACTER) {
                index += ESCAPE_SEQUENCE_LENGTH;
            } else if (current == STRING_QUOTE) {
                return index + 1;
            } else if (current == NEWLINE) {
                return index;
            } else {
                index++;
            }
        }
        return this.source.length();
    }

    private boolean isNumberStart() {
        char current = this.source.charAt(this.position);
        boolean isFractionWithoutLeadingZero = current == DECIMAL_POINT && isDigitAt(this.position + 1);
        return Character.isDigit(current) || isFractionWithoutLeadingZero;
    }

    private void scanNumber() {
        if (isHexadecimalPrefixAt(this.position)) {
            this.position += HEXADECIMAL_PREFIX_LOWER.length();
            skipWhile(LumenGlslLexer::isHexadecimalDigit);
        } else {
            skipWhile(LumenGlslLexer::isDigitOrDecimalPoint);
            skipExponent();
        }
        skipWhile(LumenGlslLexer::isIdentifierPart);
    }

    private boolean isHexadecimalPrefixAt(int index) {
        return this.source.startsWith(HEXADECIMAL_PREFIX_LOWER, index)
                || this.source.startsWith(HEXADECIMAL_PREFIX_UPPER, index);
    }

    private void skipExponent() {
        if (!isCharacterAt(this.position, 'e') && !isCharacterAt(this.position, 'E')) {
            return;
        }
        int exponentDigits = this.position + 1;
        if (isCharacterAt(exponentDigits, '+') || isCharacterAt(exponentDigits, '-')) {
            exponentDigits++;
        }
        if (!isDigitAt(exponentDigits)) {
            return;
        }
        this.position = exponentDigits;
        skipWhile(Character::isDigit);
    }

    private int operatorLength() {
        for (String operator : MULTI_CHARACTER_OPERATORS_LONGEST_FIRST) {
            if (this.source.startsWith(operator, this.position)) {
                return operator.length();
            }
        }
        return SINGLE_CHARACTER_OPERATOR_LENGTH;
    }

    private void skipWhile(IntPredicate belongsToToken) {
        while (this.position < this.source.length() && belongsToToken.test(this.source.charAt(this.position))) {
            this.position++;
        }
    }

    private boolean isCharacterAt(int index, char expected) {
        return index >= 0 && index < this.source.length() && this.source.charAt(index) == expected;
    }

    private boolean isDigitAt(int index) {
        return index < this.source.length() && Character.isDigit(this.source.charAt(index));
    }

    private static boolean isIndentation(char character) {
        return character == ' ' || character == '\t' || character == CARRIAGE_RETURN;
    }

    private static boolean isIdentifierStart(int character) {
        return character == '_' || isAsciiLetter(character);
    }

    private static boolean isIdentifierPart(int character) {
        return isIdentifierStart(character) || isAsciiDigit(character);
    }

    private static boolean isAsciiLetter(int character) {
        return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z');
    }

    private static boolean isAsciiDigit(int character) {
        return character >= '0' && character <= '9';
    }

    private static boolean isHexadecimalDigit(int character) {
        return Character.digit(character, HEXADECIMAL_RADIX) >= 0;
    }

    private static boolean isDigitOrDecimalPoint(int character) {
        return Character.isDigit(character) || character == DECIMAL_POINT;
    }
}

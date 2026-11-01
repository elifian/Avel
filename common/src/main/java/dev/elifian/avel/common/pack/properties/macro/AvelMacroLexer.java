package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token.Kind;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import java.util.ArrayList;
import java.util.List;

final class AvelMacroLexer {
    private static final String[] LONGEST_FIRST_MULTI_CHARACTER_PUNCTUATORS = {"<<=", ">>=", "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "++", "--", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "##", "->", "::"};
    private static final char LAST_BLANK_OR_CONTROL_CHARACTER = ' ';
    private static final char QUOTE_CHARACTER = '"';

    private final String text;
    private final int end;
    private final List<Token> tokens = new ArrayList<>();
    private int position;

    private AvelMacroLexer(String text, int from, int to) {
        this.text = text;
        this.position = from;
        this.end = to;
    }

    static List<Token> tokenize(String text) {
        return tokenize(text, 0, text.length());
    }

    static List<Token> tokenize(String text, int from, int to) {
        return new AvelMacroLexer(text, from, to).readAllTokens();
    }

    static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    private List<Token> readAllTokens() {
        while (this.position < this.end) {
            char character = this.text.charAt(this.position);
            if (isBlankOrControl(character)) this.position++;
            else if (AvelTextLines.isIdentifierStart(character)) readResourceLocation();
            else if (isNumberStart(character)) readNumber();
            else readPunctuator(character);
        }
        return this.tokens;
    }

    private static boolean isBlankOrControl(char character) {
        return character <= LAST_BLANK_OR_CONTROL_CHARACTER;
    }

    private void readResourceLocation() {
        int start = this.position;
        this.position = Math.min(AvelTextLines.skipIdentifier(this.text, start), this.end);
        this.tokens.add(Token.lexed(this.text.substring(start, this.position), Kind.IDENTIFIER, start));
    }

    private boolean isNumberStart(char character) {
        return isDigit(character) || (character == '.' && isDigitAt(this.position + 1));
    }

    private boolean isDigitAt(int index) {
        return index < this.end && isDigit(this.text.charAt(index));
    }

    private void readNumber() {
        int start = this.position;
        this.position++;
        while (this.position < this.end && isNumberContinuation(this.text.charAt(this.position))) this.position++;
        this.tokens.add(Token.lexed(this.text.substring(start, this.position), Kind.NUMBER, start));
    }

    private boolean isNumberContinuation(char character) {
        if (AvelTextLines.isIdentifierPart(character) || character == '.') return true;
        return isSign(character) && isExponentMarker(this.text.charAt(this.position - 1));
    }

    private static boolean isSign(char character) {
        return character == '+' || character == '-';
    }

    private static boolean isExponentMarker(char character) {
        return character == 'e' || character == 'E' || character == 'p' || character == 'P';
    }

    private void readPunctuator(char firstCharacter) {
        int start = this.position;
        String punctuator = multiCharacterPunctuatorAtPosition();
        if (punctuator == null) punctuator = String.valueOf(firstCharacter);
        this.position += punctuator.length();
        Kind kind = firstCharacter == QUOTE_CHARACTER ? Kind.QUOTE : Kind.PUNCTUATOR;
        this.tokens.add(Token.lexed(punctuator, kind, start));
    }

    private static boolean isMultiCharacterPunctuatorTail(char character) {
        return switch (character) {
            case '<', '>', '=', '&', '|', '+', '-', '#', ':' -> true;
            default -> false;
        };
    }

    private String multiCharacterPunctuatorAtPosition() {
        if (this.position + 1 >= this.end || !isMultiCharacterPunctuatorTail(this.text.charAt(this.position + 1))) {
            return null;
        }
        for (String candidate : LONGEST_FIRST_MULTI_CHARACTER_PUNCTUATORS) {
            boolean fitsInRange = this.position + candidate.length() <= this.end;
            if (fitsInRange && this.text.startsWith(candidate, this.position)) return candidate;
        }
        return null;
    }
}

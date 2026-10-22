package dev.elifian.avel.common.avsl;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.ArrayList;
import java.util.List;

final class AvslTokens {
    record Token(AvelGlslLexer.Kind kind, String text, int line) {
        boolean is(String punctuation) {
            return this.kind == AvelGlslLexer.Kind.PUNCTUATION && this.text.equals(punctuation);
        }

        boolean isWord(String word) {
            return this.kind == AvelGlslLexer.Kind.IDENTIFIER && this.text.equals(word);
        }

        boolean isIdentifier() {
            return this.kind == AvelGlslLexer.Kind.IDENTIFIER;
        }

        boolean isEnd() {
            return this.kind == AvelGlslLexer.Kind.END_OF_SOURCE;
        }

        boolean isTrivia() {
            return this.kind == AvelGlslLexer.Kind.WHITESPACE || this.kind == AvelGlslLexer.Kind.COMMENT;
        }
    }

    private AvslTokens() {
    }

    static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        int line = 1;
        for (AvelGlslLexer.Token token : AvelGlslLexer.tokenize(text)) {
            tokens.add(new Token(token.kind(), token.text(), line));
            line += newlines(token.text());
        }
        return tokens;
    }

    /** Index of the first token at or after {@code from} that is not whitespace or a comment. */
    static int skipTrivia(List<Token> tokens, int from) {
        int index = from;
        while (index < tokens.size() - 1 && tokens.get(index).isTrivia()) index++;
        return index;
    }

    /** Index of the last token before {@code from} that is not whitespace or a comment, or -1. */
    static int previousSignificant(List<Token> tokens, int from) {
        int index = from - 1;
        while (index >= 0 && tokens.get(index).isTrivia()) index--;
        return index;
    }

    static int matchingClose(List<Token> tokens, int open) {
        String opener = tokens.get(open).text();
        String closer = switch (opener) {
            case "(" -> ")";
            case "[" -> "]";
            default -> "}";
        };
        int depth = 0;
        for (int i = open; i < tokens.size() - 1; i++) {
            Token token = tokens.get(i);
            if (token.is(opener)) {
                depth++;
            } else if (token.is(closer) && --depth == 0) {
                return i;
            }
        }
        return tokens.size() - 1;
    }

    static String text(List<Token> tokens, int from, int to) {
        StringBuilder text = new StringBuilder();
        for (int i = from; i < to; i++) text.append(tokens.get(i).text());
        return text.toString();
    }

    private static int newlines(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') count++;
        }
        return count;
    }
}

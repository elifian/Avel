package dev.elifian.avel.common.avsl.parse;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.ArrayList;
import java.util.List;

public final class AvslTokens {
    public record Token(AvelGlslLexer.Kind kind, String text, int line) {
        public boolean is(String punctuation) {
            return this.kind == AvelGlslLexer.Kind.PUNCTUATION && this.text.equals(punctuation);
        }

        public boolean isWord(String word) {
            return this.kind == AvelGlslLexer.Kind.IDENTIFIER && this.text.equals(word);
        }

        public boolean isIdentifier() {
            return this.kind == AvelGlslLexer.Kind.IDENTIFIER;
        }

        public boolean isEnd() {
            return this.kind == AvelGlslLexer.Kind.END_OF_SOURCE;
        }

        public boolean isTrivia() {
            return this.kind == AvelGlslLexer.Kind.WHITESPACE || this.kind == AvelGlslLexer.Kind.COMMENT;
        }
    }

    private AvslTokens() {
    }

    public static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        int line = 1;
        for (AvelGlslLexer.Token token : AvelGlslLexer.tokenize(text)) {
            tokens.add(new Token(token.kind(), token.text(), line));
            line += newlines(token.text());
        }
        return tokens;
    }

    /** Index of the first token at or after {@code from} that is not whitespace or a comment. */
    public static int skipTrivia(List<Token> tokens, int from) {
        int index = from;
        while (index < tokens.size() - 1 && tokens.get(index).isTrivia()) index++;
        return index;
    }

    /** Index of the last token before {@code from} that is not whitespace or a comment, or -1. */
    public static int previousSignificant(List<Token> tokens, int from) {
        int index = from - 1;
        while (index >= 0 && tokens.get(index).isTrivia()) index--;
        return index;
    }

    public static int matchingClose(List<Token> tokens, int open) {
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

    /** Arguments between the parenthesis at {@code open} and its match; {@code ()} and {@code (void)} have none. */
    public static int argumentCount(List<Token> tokens, int open) {
        int close = matchingClose(tokens, open);
        int first = skipTrivia(tokens, open + 1);
        if (first == close || tokens.get(first).isWord("void") && skipTrivia(tokens, first + 1) == close) return 0;
        int count = 1;
        int depth = 0;
        for (int i = open + 1; i < close; i++) {
            Token token = tokens.get(i);
            if (token.is("(") || token.is("[") || token.is("{")) depth++;
            else if (token.is(")") || token.is("]") || token.is("}")) depth--;
            else if (depth == 0 && token.is(",")) count++;
        }
        return count;
    }

    public static String text(List<Token> tokens, int from, int to) {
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

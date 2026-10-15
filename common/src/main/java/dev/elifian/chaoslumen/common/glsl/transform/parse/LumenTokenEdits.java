package dev.elifian.chaoslumen.common.glsl.transform.parse;

import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import java.util.List;

public final class LumenTokenEdits {
    public static final int NO_CONSTANT_SUBSCRIPT = -1;
    private static final String UNSIGNED_LITERAL_SUFFIX = "[uU]$";
    private static final char NEWLINE = '\n';

    private final List<Token> tokens;
    private final String[] replacements;
    private final String[] insertedBefore;
    private final String[] appendedAfter;
    private final boolean[] isRewritten;

    public LumenTokenEdits(List<Token> tokens) {
        this.tokens = tokens;
        int count = tokens.size();
        this.replacements = new String[count];
        this.insertedBefore = new String[count];
        this.appendedAfter = new String[count];
        this.isRewritten = new boolean[count];
        for (int i = 0; i < count; i++) {
            this.replacements[i] = tokens.get(i).text();
        }
    }

    public static int constantSubscript(List<Token> tokens, int nameIndex) {
        int open = LumenGlslLexer.nextSignificant(tokens, nameIndex + 1);
        if (!tokens.get(open).isPunctuation("[")) {
            return NO_CONSTANT_SUBSCRIPT;
        }
        int number = LumenGlslLexer.nextSignificant(tokens, open + 1);
        int close = LumenGlslLexer.nextSignificant(tokens, number + 1);
        if (tokens.get(number).kind() != LumenGlslLexer.Kind.NUMBER || !tokens.get(close).isPunctuation("]")) {
            return NO_CONSTANT_SUBSCRIPT;
        }
        return parseIntegerLiteral(tokens.get(number).text());
    }

    static String newlinesOf(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == NEWLINE) {
                count++;
            }
        }
        return count == 0 ? "" : "\n".repeat(count);
    }

    public List<Token> tokens() {
        return this.tokens;
    }

    public int size() {
        return this.tokens.size();
    }

    public Token token(int index) {
        return this.tokens.get(index);
    }

    public int nextSignificant(int from) {
        return LumenGlslLexer.nextSignificant(this.tokens, from);
    }

    public int matchingClose(int openIndex) {
        return LumenGlslLexer.matchingClose(this.tokens, openIndex);
    }

    public int constantSubscript(int nameIndex) {
        return constantSubscript(this.tokens, nameIndex);
    }

    public boolean isRewritten(int index) {
        return this.isRewritten[index];
    }

    public int markRewritten(int index) {
        this.isRewritten[index] = true;
        return index;
    }

    public int replaceToken(int index, String text) {
        this.replacements[index] = text;
        return markRewritten(index);
    }

    void dropToken(int index) {
        replaceToken(index, "");
    }

    public int replaceSubscripted(int nameIndex, String text) {
        int open = nextSignificant(nameIndex + 1);
        int close = matchingClose(open);
        replaceToken(nameIndex, text);
        blank(nameIndex + 1, close);
        return close;
    }

    public void blank(int from, int to) {
        for (int i = from; i <= to; i++) {
            replaceToken(i, newlinesOf(this.tokens.get(i).text()));
        }
    }

    public void replaceKeepingLineCount(int from, int to, String text) {
        int originalLines = 0;
        for (int i = from; i <= to; i++) {
            originalLines += newlinesOf(this.tokens.get(i).text()).length();
        }
        int missingLines = originalLines - newlinesOf(text).length();
        for (int i = from; i <= to; i++) {
            replaceToken(i, "");
        }
        this.replacements[from] = missingLines > 0 ? text + "\n".repeat(missingLines) : text;
    }

    public void insertBefore(int index, String text) {
        this.insertedBefore[index] = text;
    }

    public void appendAfter(int index, String text) {
        String existing = this.appendedAfter[index];
        this.appendedAfter[index] = existing == null ? text : existing + text;
    }

    public String replacedText(int from, int toExclusive) {
        StringBuilder text = new StringBuilder();
        for (int i = from; i < toExclusive; i++) {
            text.append(this.replacements[i]);
        }
        return text.toString();
    }

    public String render() {
        StringBuilder text = new StringBuilder(this.tokens.size() * 4);
        for (int i = 0; i < this.tokens.size(); i++) {
            appendIfPresent(text, this.insertedBefore[i]);
            text.append(this.replacements[i]);
            appendIfPresent(text, this.appendedAfter[i]);
        }
        return text.toString();
    }

    private static void appendIfPresent(StringBuilder text, String insertion) {
        if (insertion != null) {
            text.append(insertion);
        }
    }

    private static int parseIntegerLiteral(String literal) {
        try {
            return Integer.decode(literal.replaceAll(UNSIGNED_LITERAL_SUFFIX, ""));
        } catch (NumberFormatException malformedLiteral) {
            return NO_CONSTANT_SUBSCRIPT;
        }
    }
}

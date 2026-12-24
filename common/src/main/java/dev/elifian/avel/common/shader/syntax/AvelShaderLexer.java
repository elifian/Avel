package dev.elifian.avel.common.shader.syntax;

import java.util.ArrayList;
import java.util.List;

/** Splits AvelSL source into tokens, dropping whitespace and comments. */
public final class AvelShaderLexer {
    public enum Kind { IDENTIFIER, INTEGER, FLOAT, STRING, PUNCTUATION, END }

    /** A token; {@code text} is the source spelling, string tokens included with their quotes, at character {@code offset}. */
    public record Token(Kind kind, String text, int line, int offset) {
        public boolean is(String punctuation) {
            return this.kind == Kind.PUNCTUATION && this.text.equals(punctuation);
        }

        public boolean isWord(String word) {
            return this.kind == Kind.IDENTIFIER && this.text.equals(word);
        }
    }

    private static final String[] PUNCTUATION = {
            "<<=", ">>=", "++", "--", "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "^^", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=",
            "(", ")", "[", "]", "{", "}", ".", ",", ";", ":", "?", "=", "+", "-", "*", "/", "%", "<", ">", "!", "~", "&", "|", "^"
    };

    private final String file;
    private final String text;
    private final List<AvelShaderProblem> problems;
    private final List<Token> tokens = new ArrayList<>();
    private int index;
    private int line = 1;

    private AvelShaderLexer(String file, String text, List<AvelShaderProblem> problems) {
        this.file = file;
        this.text = text;
        this.problems = problems;
    }

    /** Returns the tokens of {@code text} ending with an {@link Kind#END} token; malformed input is reported to {@code problems} and skipped. */
    public static List<Token> tokenize(String file, String text, List<AvelShaderProblem> problems) {
        AvelShaderLexer lexer = new AvelShaderLexer(file, text, problems);
        lexer.run();
        return lexer.tokens;
    }

    private void run() {
        while (this.index < this.text.length()) {
            char next = this.text.charAt(this.index);
            if (next == '\n') {
                this.line++;
                this.index++;
            } else if (Character.isWhitespace(next)) {
                this.index++;
            } else if (this.text.startsWith("//", this.index)) {
                this.skipLine();
            } else if (this.text.startsWith("/*", this.index)) {
                this.skipBlockComment();
            } else if (next == '#') {
                this.problem("AvelSL has no preprocessor: test an option with if, declare constants with const and import files with import");
                this.skipLine();
            } else if (Character.isLetter(next) || next == '_') {
                this.word();
            } else if (Character.isDigit(next) || next == '.' && this.index + 1 < this.text.length() && Character.isDigit(this.text.charAt(this.index + 1))) {
                this.number();
            } else if (next == '"') {
                this.string();
            } else {
                this.punctuation();
            }
        }
        this.tokens.add(new Token(Kind.END, "", this.line, this.index));
    }

    private void skipLine() {
        while (this.index < this.text.length() && this.text.charAt(this.index) != '\n') this.index++;
    }

    private void skipBlockComment() {
        int startLine = this.line;
        int end = this.text.indexOf("*/", this.index + 2);
        int stop = end < 0 ? this.text.length() : end + 2;
        for (int i = this.index; i < stop; i++) {
            if (this.text.charAt(i) == '\n') this.line++;
        }
        this.index = stop;
        if (end < 0) this.problems.add(new AvelShaderProblem(new AvelShaderLocation(this.file, startLine), "unclosed /* comment"));
    }

    private void word() {
        int start = this.index;
        while (this.index < this.text.length() && (Character.isLetterOrDigit(this.text.charAt(this.index)) || this.text.charAt(this.index) == '_')) this.index++;
        this.tokens.add(new Token(Kind.IDENTIFIER, this.text.substring(start, this.index), this.line, start));
    }

    private void number() {
        int start = this.index;
        boolean isFloat = false;
        if (this.text.startsWith("0x", this.index) || this.text.startsWith("0X", this.index)) {
            this.index += 2;
            while (this.index < this.text.length() && Character.digit(this.text.charAt(this.index), 16) >= 0) this.index++;
        } else {
            while (this.index < this.text.length() && Character.isDigit(this.text.charAt(this.index))) this.index++;
            if (this.index < this.text.length() && this.text.charAt(this.index) == '.') {
                isFloat = true;
                this.index++;
                while (this.index < this.text.length() && Character.isDigit(this.text.charAt(this.index))) this.index++;
            }
            if (this.index < this.text.length() && (this.text.charAt(this.index) == 'e' || this.text.charAt(this.index) == 'E')) {
                isFloat = true;
                this.index++;
                if (this.index < this.text.length() && (this.text.charAt(this.index) == '+' || this.text.charAt(this.index) == '-')) this.index++;
                while (this.index < this.text.length() && Character.isDigit(this.text.charAt(this.index))) this.index++;
            }
        }
        if (this.index < this.text.length()) {
            char suffix = this.text.charAt(this.index);
            if (suffix == 'f' || suffix == 'F') {
                isFloat = true;
                this.index++;
            } else if (!isFloat && (suffix == 'u' || suffix == 'U')) {
                this.index++;
            }
        }
        String spelling = this.text.substring(start, this.index);
        if (this.index < this.text.length() && (Character.isLetterOrDigit(this.text.charAt(this.index)) || this.text.charAt(this.index) == '_')) {
            this.problem("malformed number '" + spelling + this.text.charAt(this.index) + "'");
            while (this.index < this.text.length() && Character.isLetterOrDigit(this.text.charAt(this.index))) this.index++;
        }
        this.tokens.add(new Token(isFloat ? Kind.FLOAT : Kind.INTEGER, spelling, this.line, start));
    }

    private void string() {
        int start = this.index;
        this.index++;
        while (this.index < this.text.length() && this.text.charAt(this.index) != '"' && this.text.charAt(this.index) != '\n') this.index++;
        if (this.index >= this.text.length() || this.text.charAt(this.index) != '"') {
            this.problem("unclosed string");
            this.tokens.add(new Token(Kind.STRING, this.text.substring(start, this.index) + "\"", this.line, start));
            return;
        }
        this.index++;
        this.tokens.add(new Token(Kind.STRING, this.text.substring(start, this.index), this.line, start));
    }

    private void punctuation() {
        for (String candidate : PUNCTUATION) {
            if (this.text.startsWith(candidate, this.index)) {
                this.tokens.add(new Token(Kind.PUNCTUATION, candidate, this.line, this.index));
                this.index += candidate.length();
                return;
            }
        }
        this.problem("unexpected character '" + this.text.charAt(this.index) + "'");
        this.index++;
    }

    private void problem(String message) {
        this.problems.add(new AvelShaderProblem(new AvelShaderLocation(this.file, this.line), message));
    }
}

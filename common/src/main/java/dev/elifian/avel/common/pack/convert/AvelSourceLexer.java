package dev.elifian.avel.common.pack.convert;

import java.util.ArrayList;
import java.util.List;

/** Splits GLSL source into tokens that keep their comments, so converted code carries the author's notes along. */
final class AvelSourceLexer {
    enum Kind { WORD, NUMBER, SYMBOL, DIRECTIVE }

    /**
     * One token; {@code comments} are the comments on the lines before it and {@code trailing} those after it on its own
     * line. A directive token holds the line after {@code #} without its comments.
     */
    record Token(Kind kind, String text, String file, int line, List<String> comments, List<String> trailing) {
        Token bare() {
            return new Token(this.kind, this.text, this.file, this.line, List.of(), List.of());
        }

        Token withText(String other) {
            return new Token(this.kind, other, this.file, this.line, this.comments, this.trailing);
        }

        boolean is(String symbol) {
            return this.kind != Kind.DIRECTIVE && this.text.equals(symbol);
        }

        boolean isWord() {
            return this.kind == Kind.WORD;
        }
    }

    private static final String[] SYMBOLS = {"<<=", ">>=", "++", "--", "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "^^", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "##"};

    private final String text;
    private final String file;
    private final List<Token> tokens = new ArrayList<>();
    private List<String> pendingComments = new ArrayList<>();
    private int position;
    private int line = 1;
    private int lastTokenLine = -1;

    private AvelSourceLexer(String text, String file) {
        this.text = text;
        this.file = file;
    }

    static List<Token> tokenize(String text, String file) {
        AvelSourceLexer lexer = new AvelSourceLexer(text, file);
        lexer.run();
        return lexer.tokens;
    }

    private void run() {
        boolean isLineStart = true;
        while (this.position < this.text.length()) {
            char c = this.text.charAt(this.position);
            if (c == '\n') {
                this.line++;
                this.position++;
                isLineStart = true;
            } else if (c == '\\' && this.peek(1) == '\n') {
                this.position += 2;
                this.line++;
            } else if (Character.isWhitespace(c)) {
                this.position++;
            } else if (c == '/' && this.peek(1) == '/') {
                int end = this.lineEnd(this.position);
                this.comment(this.text.substring(this.position, end).stripTrailing());
                this.position = end;
            } else if (c == '/' && this.peek(1) == '*') {
                int end = this.text.indexOf("*/", this.position + 2);
                end = end < 0 ? this.text.length() : end + 2;
                String body = this.text.substring(this.position, end);
                this.comment(body);
                this.line += (int) body.chars().filter(character -> character == '\n').count();
                this.position = end;
            } else if (c == '#' && isLineStart) {
                this.directive();
                isLineStart = true;
            } else {
                this.token();
                isLineStart = false;
            }
        }
    }

    private char peek(int offset) {
        int index = this.position + offset;
        return index < this.text.length() ? this.text.charAt(index) : '\0';
    }

    private int lineEnd(int from) {
        int end = this.text.indexOf('\n', from);
        return end < 0 ? this.text.length() : end;
    }

    /** A comment on the line of the token before it trails that token; any other comment leads the next one. */
    private void comment(String body) {
        if (this.lastTokenLine == this.line && !this.tokens.isEmpty()) this.tokens.get(this.tokens.size() - 1).trailing().add(body);
        else this.pendingComments.add(body);
    }

    private void directive() {
        int startLine = this.line;
        StringBuilder body = new StringBuilder();
        List<String> trailing = new ArrayList<>();
        this.position++;
        while (this.position < this.text.length()) {
            char c = this.text.charAt(this.position);
            if (c == '\n') break;
            if (c == '\\' && (this.peek(1) == '\n' || this.peek(1) == '\r' && this.peek(2) == '\n')) {
                this.position += this.peek(1) == '\r' ? 3 : 2;
                this.line++;
                body.append(' ');
            } else if (c == '/' && this.peek(1) == '/') {
                int end = this.lineEnd(this.position);
                trailing.add(this.text.substring(this.position, end).stripTrailing());
                this.position = end;
            } else if (c == '/' && this.peek(1) == '*') {
                int end = this.text.indexOf("*/", this.position + 2);
                end = end < 0 ? this.text.length() : end + 2;
                String comment = this.text.substring(this.position, end);
                this.line += (int) comment.chars().filter(character -> character == '\n').count();
                trailing.add(comment);
                body.append(' ');
                this.position = end;
            } else {
                body.append(c);
                this.position++;
            }
        }
        this.add(new Token(Kind.DIRECTIVE, body.toString().strip(), this.file, startLine, this.pendingComments, trailing));
        this.lastTokenLine = -1;
    }

    private void token() {
        int start = this.position;
        char c = this.text.charAt(start);
        Kind kind;
        if (Character.isLetter(c) || c == '_') {
            while (this.position < this.text.length() && (Character.isLetterOrDigit(this.text.charAt(this.position)) || this.text.charAt(this.position) == '_')) this.position++;
            kind = Kind.WORD;
        } else if (Character.isDigit(c) || c == '.' && Character.isDigit(this.peek(1))) {
            this.number();
            kind = Kind.NUMBER;
        } else {
            this.position += this.symbolLength();
            kind = Kind.SYMBOL;
        }
        this.add(new Token(kind, this.text.substring(start, this.position), this.file, this.line, this.pendingComments, new ArrayList<>()));
        this.lastTokenLine = this.line;
    }

    private void number() {
        if (this.text.charAt(this.position) == '0' && (this.peek(1) == 'x' || this.peek(1) == 'X')) {
            this.position += 2;
            while (this.position < this.text.length() && Character.digit(this.text.charAt(this.position), 16) >= 0) this.position++;
        } else {
            while (this.position < this.text.length() && (Character.isDigit(this.text.charAt(this.position)) || this.text.charAt(this.position) == '.')) this.position++;
            char c = this.peek(0);
            if ((c == 'e' || c == 'E') && (Character.isDigit(this.peek(1)) || (this.peek(1) == '-' || this.peek(1) == '+') && Character.isDigit(this.peek(2)))) {
                this.position += 2;
                while (this.position < this.text.length() && Character.isDigit(this.text.charAt(this.position))) this.position++;
            }
        }
        char suffix = this.peek(0);
        if (suffix == 'f' || suffix == 'F' || suffix == 'u' || suffix == 'U') this.position++;
        else if ((suffix == 'l' || suffix == 'L') && (this.peek(1) == 'f' || this.peek(1) == 'F')) this.position += 2;
    }

    private int symbolLength() {
        for (String symbol : SYMBOLS) {
            if (this.text.startsWith(symbol, this.position)) return symbol.length();
        }
        return 1;
    }

    private void add(Token token) {
        this.tokens.add(token);
        this.pendingComments = new ArrayList<>();
    }
}

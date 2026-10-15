package dev.elifian.chaoslumen.common.pack.properties.macro;

import java.util.List;
import java.util.Set;

public final class LumenMacroTable {
    public static final class Token {
        enum Kind {
            IDENTIFIER,
            NUMBER,
            PUNCTUATOR,
            QUOTE
        }

        private static final int GENERATED_POSITION = -1;

        final String text;
        final Kind kind;
        public final int start;
        final Set<String> hideSet;

        private Token(String text, Kind kind, int start, Set<String> hideSet) {
            this.text = text;
            this.kind = kind;
            this.start = start;
            this.hideSet = hideSet;
        }

        static Token lexed(String text, Kind kind, int start) {
            return new Token(text, kind, start, Set.of());
        }

        static Token generated(String text, Kind kind) {
            return new Token(text, kind, GENERATED_POSITION, Set.of());
        }

        public int end() {
            return this.start + this.text.length();
        }

        boolean isFromSource() {
            return this.start != GENERATED_POSITION;
        }

        boolean isIdentifier() {
            return this.kind == Kind.IDENTIFIER;
        }

        boolean isIdentifier(String name) {
            return isIdentifier() && this.text.equals(name);
        }

        boolean isNumber() {
            return this.kind == Kind.NUMBER;
        }

        boolean isWord() {
            return isIdentifier() || isNumber();
        }

        boolean isPunctuator() {
            return this.kind == Kind.PUNCTUATOR;
        }

        boolean isPunctuator(String symbol) {
            return isPunctuator() && this.text.equals(symbol);
        }

        boolean isHiddenFrom(String macroName) {
            return this.hideSet.contains(macroName);
        }

        Token generatedWithHideSet(Set<String> newHideSet) {
            return new Token(this.text, this.kind, GENERATED_POSITION, newHideSet);
        }

        @Override
        public String toString() {
            return this.text;
        }
    }

    private final LumenMacroProblems problems;
    private final LumenMacroDefinitions definitions;
    private final LumenMacroExpander expander;
    private final LumenIfExpressionEvaluator ifExpressionEvaluator;

    public LumenMacroTable(List<String> problems) {
        this.problems = new LumenMacroProblems(problems);
        this.definitions = new LumenMacroDefinitions(this.problems);
        this.expander = new LumenMacroExpander(this.definitions, this.problems);
        this.ifExpressionEvaluator = new LumenIfExpressionEvaluator(this.definitions, this.expander, this.problems);
    }

    public static List<Token> tokenize(String text, int from, int to) {
        return LumenMacroLexer.tokenize(text, from, to);
    }

    public static String render(List<Token> tokens, String original) {
        return LumenMacroRenderer.render(tokens, original);
    }

    public void location(String location) {
        this.problems.setLocation(location);
    }

    public void reportProblem(String message) {
        this.problems.report(message);
    }

    public boolean isDefined(String name) {
        return this.definitions.isDefined(name);
    }

    public void define(String name, String value) {
        this.definitions.defineObjectLike(name, value);
    }

    public void defineDirective(String body) {
        this.definitions.defineFromDirective(body);
    }

    public void undefine(String name) {
        this.definitions.undefine(name);
    }

    public boolean containsMacro(String text, int from, int to) {
        return this.definitions.isAnyUsedIn(text, from, to);
    }

    public boolean endsInsideInvocation(String text, int from, int to) {
        return containsMacro(text, from, to) && this.expander.endsInsideInvocation(tokenize(text, from, to));
    }

    public List<Token> expand(List<Token> tokens) {
        return this.expander.expand(tokens);
    }

    public boolean evaluate(String expression) {
        return this.ifExpressionEvaluator.evaluate(expression);
    }
}

package dev.elifian.avel.common.pack.properties.macro;

import java.util.List;
import java.util.Set;

public final class AvelMacroTable {
    public static final class Token {
        enum Kind {
            IDENTIFIER, NUMBER, PUNCTUATOR, QUOTE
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

    private final AvelMacroProblems problems;
    private final AvelMacroDefinitions definitions;
    private final AvelMacroExpander expander;
    private final AvelIfExpressionEvaluator ifExpressionEvaluator;

    public AvelMacroTable(List<String> problems) {
        this(problems, new AvelMacroEvaluationCache());
    }

    public AvelMacroTable(List<String> problems, AvelMacroEvaluationCache evaluations) {
        this.problems = new AvelMacroProblems(problems);
        this.definitions = new AvelMacroDefinitions(this.problems);
        this.expander = new AvelMacroExpander(this.definitions, this.problems);
        this.ifExpressionEvaluator = new AvelIfExpressionEvaluator(this.definitions, this.expander, this.problems, evaluations);
    }

    public static List<Token> tokenize(String text, int from, int to) {
        return AvelMacroLexer.tokenize(text, from, to);
    }

    public static String render(List<Token> tokens, String original) {
        return AvelMacroRenderer.render(tokens, original);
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

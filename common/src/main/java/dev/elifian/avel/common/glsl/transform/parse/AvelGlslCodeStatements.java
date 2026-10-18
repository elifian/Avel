package dev.elifian.avel.common.glsl.transform.parse;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Statement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import java.util.ArrayList;
import java.util.List;

final class AvelGlslCodeStatements {
    private final List<Token> tokens;
    private final List<Statement> statements = new ArrayList<>();
    private final List<Integer> significantIndices = new ArrayList<>();
    private int bracketDepth;
    private int pendingTernaries;

    private AvelGlslCodeStatements(List<Token> tokens) {
        this.tokens = tokens;
    }

    static List<Statement> splitCodeStatements(List<Token> tokens) {
        return new AvelGlslCodeStatements(tokens).split();
    }

    private List<Statement> split() {
        int endOfSource = this.tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = this.tokens.get(i);
            if (token.isTrivia()) continue;
            if (token.isPunctuation("{")) {
                i = openBrace(i);
            } else if (token.isPunctuation("}")) {
                startNewStatement();
            } else {
                this.significantIndices.add(i);
                trackPunctuation(token);
            }
        }
        return this.statements;
    }

    private void trackPunctuation(Token token) {
        if (token.kind() != AvelGlslLexer.Kind.PUNCTUATION) {
            return;
        }
        switch (token.text()) {
            case "(", "[" -> this.bracketDepth++;
            case ")", "]" -> this.bracketDepth--;
            case ";" -> finishStatementAtSemicolon();
            case "?" -> this.pendingTernaries++;
            case ":" -> finishLabel();
            default -> {
            }
        }
    }

    private void finishLabel() {
        if (this.pendingTernaries > 0) this.pendingTernaries--;
        else if (this.bracketDepth == 0 && isLabel()) startNewStatement();
    }

    private boolean isLabel() {
        Token first = this.tokens.get(this.significantIndices.get(0));
        return first.isIdentifier("case") || first.isIdentifier("default");
    }

    private int openBrace(int index) {
        if (opensCodeBlock()) {
            startNewStatement();
            return index;
        }
        int close = AvelGlslLexer.matchingClose(this.tokens, index);
        this.significantIndices.add(index);
        this.significantIndices.add(close);
        return close;
    }

    private boolean opensCodeBlock() {
        if (this.significantIndices.isEmpty()) return true;
        Token previous = this.tokens.get(this.significantIndices.get(this.significantIndices.size() - 1));
        return previous.isPunctuation(")") || previous.isIdentifier("else") || previous.isIdentifier("do");
    }

    private void finishStatementAtSemicolon() {
        if (this.bracketDepth > 0) {
            return;
        }
        int firstIndex = this.significantIndices.get(0);
        int lastIndex = this.significantIndices.get(this.significantIndices.size() - 1);
        this.statements.add(new Statement(firstIndex, lastIndex, List.copyOf(this.significantIndices)));
        startNewStatement();
    }

    private void startNewStatement() {
        this.significantIndices.clear();
        this.bracketDepth = 0;
        this.pendingTernaries = 0;
    }
}

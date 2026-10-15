package dev.elifian.chaoslumen.common.glsl.transform.parse;

import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.Statement;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import java.util.ArrayList;
import java.util.List;

final class LumenGlslStatementSplitter {
    private final List<Token> tokens;
    private final List<Statement> statements = new ArrayList<>();
    private final List<Integer> significantIndices = new ArrayList<>();
    private int bracketDepth;
    private int braceDepth;
    private boolean isInsideFunctionBody;

    private LumenGlslStatementSplitter(List<Token> tokens) {
        this.tokens = tokens;
    }

    static List<Statement> splitTopLevelStatements(List<Token> tokens) {
        return new LumenGlslStatementSplitter(tokens).split();
    }

    private List<Statement> split() {
        int endOfSource = this.tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = this.tokens.get(i);
            if (token.isTrivia()) {
                continue;
            }
            this.significantIndices.add(i);
            if (token.kind() == LumenGlslLexer.Kind.PUNCTUATION) {
                trackPunctuation(token.text());
            }
        }
        if (!this.significantIndices.isEmpty()) {
            finishStatement();
        }
        return this.statements;
    }

    private void trackPunctuation(String punctuation) {
        switch (punctuation) {
            case "(", "[" -> this.bracketDepth++;
            case ")", "]" -> this.bracketDepth--;
            case "{" -> openBrace();
            case "}" -> closeBrace();
            case ";" -> finishStatementAtSemicolon();
            default -> {
            }
        }
    }

    private void openBrace() {
        if (isAtTopLevel()) {
            this.isInsideFunctionBody = isBraceAfterParameterList();
        }
        this.braceDepth++;
    }

    private boolean isBraceAfterParameterList() {
        int braceSignificantPosition = this.significantIndices.size() - 1;
        if (braceSignificantPosition < 1) {
            return false;
        }
        int previousIndex = this.significantIndices.get(braceSignificantPosition - 1);
        return this.tokens.get(previousIndex).isPunctuation(")");
    }

    private void closeBrace() {
        this.braceDepth--;
        if (isAtTopLevel() && this.isInsideFunctionBody) {
            finishStatement();
            this.isInsideFunctionBody = false;
        }
    }

    private void finishStatementAtSemicolon() {
        boolean isOutsideBrackets = this.bracketDepth <= 0;
        if (isAtTopLevel() && isOutsideBrackets) {
            finishStatement();
        }
    }

    private boolean isAtTopLevel() {
        return this.braceDepth == 0;
    }

    private void finishStatement() {
        int firstIndex = this.significantIndices.get(0);
        int lastIndex = this.significantIndices.get(this.significantIndices.size() - 1);
        this.statements.add(new Statement(firstIndex, lastIndex, List.copyOf(this.significantIndices)));
        this.significantIndices.clear();
        this.bracketDepth = 0;
    }
}

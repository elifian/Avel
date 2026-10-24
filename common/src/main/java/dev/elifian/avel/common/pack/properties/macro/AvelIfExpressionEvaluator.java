package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.properties.macro.AvelIfExpressionParser.MalformedExpressionException;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token.Kind;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class AvelIfExpressionEvaluator {
    private static final String DEFINED_OPERATOR = "defined";
    private static final Token DEFINED_TRUE = Token.generated("1", Kind.NUMBER);
    private static final Token DEFINED_FALSE = Token.generated("0", Kind.NUMBER);
    private static final int BARE_OPERAND_TOKEN_COUNT = 1;
    private static final int PARENTHESIZED_OPERAND_TOKEN_COUNT = 3;

    private final AvelMacroDefinitions definitions;
    private final AvelMacroExpander expander;
    private final AvelMacroProblems problems;
    private final AvelMacroEvaluationCache cache;

    AvelIfExpressionEvaluator(AvelMacroDefinitions definitions, AvelMacroExpander expander, AvelMacroProblems problems, AvelMacroEvaluationCache cache) {
        this.definitions = definitions;
        this.expander = expander;
        this.problems = problems;
        this.cache = cache;
    }

    boolean evaluate(String expression) {
        AvelMacroEvaluationCache.Evaluation cached = this.cache.find(expression);
        if (cached != null && this.definitions.matches(cached.reads())) return cached.result();
        int reportedBefore = this.problems.count();
        this.definitions.startRecordingReads();
        boolean result = evaluateUncached(expression);
        Map<String, AvelMacroDefinition> reads = this.definitions.stopRecordingReads();
        if (this.problems.count() == reportedBefore) this.cache.store(expression, result, reads);
        return result;
    }

    private boolean evaluateUncached(String expression) {
        List<Token> tokens = AvelMacroLexer.tokenize(expression);
        if (tokens.isEmpty()) {
            this.problems.report("#if with no expression");
            return false;
        }
        List<Token> sourceDefinedResolved = replaceDefinedOperators(tokens);
        List<Token> expanded = this.expander.expand(sourceDefinedResolved);
        List<Token> expansionDefinedResolved = replaceDefinedOperators(expanded);
        try {
            return new AvelIfExpressionParser(expansionDefinedResolved).parseCompleteExpression().isTrue();
        } catch (MalformedExpressionException | ArithmeticException unevaluable) {
            this.problems.report("cannot evaluate #if " + expression.trim());
            return false;
        }
    }

    private List<Token> replaceDefinedOperators(List<Token> tokens) {
        List<Token> replaced = new ArrayList<>(tokens.size());
        int index = 0;
        while (index < tokens.size()) {
            Token token = tokens.get(index);
            index++;
            if (!token.isIdentifier(DEFINED_OPERATOR)) {
                replaced.add(token);
                continue;
            }
            DefinedOperand operand = readDefinedOperand(tokens, index);
            if (operand == null) {
                this.problems.report("malformed defined() operator");
                replaced.add(DEFINED_FALSE);
                continue;
            }
            replaced.add(this.definitions.isDefined(operand.macroName()) ? DEFINED_TRUE : DEFINED_FALSE);
            index += operand.tokenCount();
        }
        return replaced;
    }

    private static DefinedOperand readDefinedOperand(List<Token> tokens, int operandStart) {
        if (operandStart < tokens.size() && tokens.get(operandStart).isIdentifier()) {
            return new DefinedOperand(tokens.get(operandStart).text, BARE_OPERAND_TOKEN_COUNT);
        }
        if (isParenthesizedIdentifierAt(tokens, operandStart)) {
            return new DefinedOperand(tokens.get(operandStart + 1).text, PARENTHESIZED_OPERAND_TOKEN_COUNT);
        }
        return null;
    }

    private static boolean isParenthesizedIdentifierAt(List<Token> tokens, int start) {
        return start + PARENTHESIZED_OPERAND_TOKEN_COUNT <= tokens.size() && tokens.get(start).isPunctuator("(") && tokens.get(start + 1).isIdentifier() && tokens.get(start + 2).isPunctuator(")");
    }

    private record DefinedOperand(String macroName, int tokenCount) {
    }
}

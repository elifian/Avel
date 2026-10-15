package dev.elifian.chaoslumen.common.glsl.transform.parse;

import static dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.NO_TOKEN;

import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.Declarator;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.ParsedStatement;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.Statement;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslDeclarations.StatementKind;
import dev.elifian.chaoslumen.common.glsl.transform.parse.LumenGlslLexer.Token;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class LumenGlslDeclarationParser {
    private static final Set<String> QUALIFIERS = Set.of("uniform", "in", "out", "inout", "attribute", "varying",
            "const", "flat", "smooth", "noperspective", "centroid", "invariant", "precise", "highp", "mediump", "lowp",
            "readonly", "writeonly", "coherent", "volatile", "restrict", "buffer", "shared", "patch", "sample");
    private static final Set<String> KEYWORDS_THAT_ARE_NOT_TYPES = Set.of("struct", "precision");
    private static final String LAYOUT_KEYWORD = "layout";
    private static final String WHITESPACE = "\\s+";

    private final List<Token> tokens;
    private final Statement statement;
    private final List<Integer> significantIndices;
    private final Set<String> qualifiers = new LinkedHashSet<>();
    private int layoutFrom = NO_TOKEN;
    private int layoutTo = NO_TOKEN;
    private int position;

    private LumenGlslDeclarationParser(List<Token> tokens, Statement statement) {
        this.tokens = tokens;
        this.statement = statement;
        this.significantIndices = statement.significant();
    }

    static ParsedStatement parse(List<Token> tokens, Statement statement) {
        return new LumenGlslDeclarationParser(tokens, statement).parseStatement();
    }

    private ParsedStatement parseStatement() {
        readQualifiersAndLayouts();
        if (!isAtTypeName()) {
            return otherStatement();
        }
        String baseType = currentToken().text();
        this.position++;
        if (isAtEnd() || isAtPunctuation("{")) {
            return otherStatement();
        }
        String type = baseType + readArraySuffixes();
        int prefixEnd = this.significantIndices.get(this.position - 1);
        if (!isAtIdentifier()) {
            return otherStatement();
        }
        if (isNextPunctuation("(")) {
            return functionStatement(type, prefixEnd);
        }
        return parseVariableDeclaration(type, prefixEnd);
    }

    private void readQualifiersAndLayouts() {
        while (!isAtEnd()) {
            if (isAtLayoutQualifier()) {
                readLayoutQualifier();
            } else if (isAtQualifier()) {
                this.qualifiers.add(currentToken().text());
                this.position++;
            } else {
                return;
            }
        }
    }

    private boolean isAtLayoutQualifier() {
        return currentToken().isIdentifier(LAYOUT_KEYWORD) && isNextPunctuation("(");
    }

    private void readLayoutQualifier() {
        int closingParenthesis = closingBracketPosition(this.position + 1);
        if (this.layoutFrom == NO_TOKEN) {
            this.layoutFrom = currentIndex();
        }
        this.layoutTo = this.significantIndices.get(closingParenthesis);
        this.position = closingParenthesis + 1;
    }

    private boolean isAtQualifier() {
        Token token = currentToken();
        return token.kind() == LumenGlslLexer.Kind.IDENTIFIER && QUALIFIERS.contains(token.text());
    }

    private boolean isAtTypeName() {
        return isAtIdentifier() && !KEYWORDS_THAT_ARE_NOT_TYPES.contains(currentToken().text());
    }

    private ParsedStatement functionStatement(String returnType, int prefixEnd) {
        int lastIndex = this.significantIndices.get(this.significantIndices.size() - 1);
        boolean isDefinition = this.tokens.get(lastIndex).isPunctuation("}");
        return new ParsedStatement(StatementKind.FUNCTION, this.statement, this.qualifiers, this.layoutFrom,
                this.layoutTo, returnType, List.of(), prefixEnd, currentIndex(), isDefinition);
    }

    private ParsedStatement parseVariableDeclaration(String type, int prefixEnd) {
        List<Declarator> declarators = new ArrayList<>();
        while (!isAtEnd()) {
            if (!isAtIdentifier()) {
                return otherStatement();
            }
            int nameIndex = currentIndex();
            this.position++;
            String arraySuffix = readArraySuffixes();
            skipInitializer();
            if (isAtEnd()) {
                return otherStatement();
            }
            int lastIndex = this.significantIndices.get(this.position - 1);
            declarators.add(new Declarator(nameIndex, this.tokens.get(nameIndex).text(), arraySuffix, lastIndex));
            Token separator = currentToken();
            this.position++;
            if (separator.isPunctuation(";")) {
                break;
            }
            if (!separator.isPunctuation(",")) {
                return otherStatement();
            }
        }
        return new ParsedStatement(StatementKind.DECLARATION, this.statement, this.qualifiers, this.layoutFrom,
                this.layoutTo, type, List.copyOf(declarators), prefixEnd, NO_TOKEN, false);
    }

    private String readArraySuffixes() {
        StringBuilder suffixes = new StringBuilder();
        while (isAtPunctuation("[")) {
            int closingBracket = closingBracketPosition(this.position);
            suffixes.append(textWithoutWhitespace(this.position, closingBracket));
            this.position = closingBracket + 1;
        }
        return suffixes.toString();
    }

    private void skipInitializer() {
        if (!isAtPunctuation("=")) {
            return;
        }
        this.position++;
        int depth = 0;
        while (!isAtEnd()) {
            Token token = currentToken();
            if (isOpeningBracket(token)) {
                depth++;
            } else if (isClosingBracket(token)) {
                depth--;
            } else if (depth == 0 && isDeclaratorSeparator(token)) {
                return;
            }
            this.position++;
        }
    }

    private ParsedStatement otherStatement() {
        return new ParsedStatement(StatementKind.OTHER, this.statement, this.qualifiers, this.layoutFrom,
                this.layoutTo, "", List.of(), NO_TOKEN, NO_TOKEN, false);
    }

    private int closingBracketPosition(int openingPosition) {
        int depth = 0;
        for (int candidate = openingPosition; candidate < this.significantIndices.size(); candidate++) {
            Token token = tokenAt(candidate);
            if (isOpeningBracket(token)) {
                depth++;
            } else if (isClosingBracket(token)) {
                depth--;
                if (depth == 0) {
                    return candidate;
                }
            }
        }
        return this.significantIndices.size() - 1;
    }

    private String textWithoutWhitespace(int fromPosition, int toPosition) {
        int fromIndex = this.significantIndices.get(fromPosition);
        int toIndex = this.significantIndices.get(toPosition);
        return LumenGlslLexer.text(this.tokens, fromIndex, toIndex + 1).replaceAll(WHITESPACE, "");
    }

    private boolean isAtEnd() {
        return this.position >= this.significantIndices.size();
    }

    private boolean isAtIdentifier() {
        return !isAtEnd() && currentToken().kind() == LumenGlslLexer.Kind.IDENTIFIER;
    }

    private boolean isAtPunctuation(String punctuation) {
        return !isAtEnd() && currentToken().isPunctuation(punctuation);
    }

    private boolean isNextPunctuation(String punctuation) {
        int nextPosition = this.position + 1;
        return nextPosition < this.significantIndices.size() && tokenAt(nextPosition).isPunctuation(punctuation);
    }

    private int currentIndex() {
        return this.significantIndices.get(this.position);
    }

    private Token currentToken() {
        return tokenAt(this.position);
    }

    private Token tokenAt(int significantPosition) {
        return this.tokens.get(this.significantIndices.get(significantPosition));
    }

    private static boolean isOpeningBracket(Token token) {
        return token.isPunctuation("(") || token.isPunctuation("[") || token.isPunctuation("{");
    }

    private static boolean isClosingBracket(Token token) {
        return token.isPunctuation(")") || token.isPunctuation("]") || token.isPunctuation("}");
    }

    private static boolean isDeclaratorSeparator(Token token) {
        return token.isPunctuation(",") || token.isPunctuation(";");
    }
}

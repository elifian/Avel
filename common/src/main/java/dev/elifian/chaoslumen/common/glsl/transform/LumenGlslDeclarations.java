package dev.elifian.chaoslumen.common.glsl.transform;

import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslLexer.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class LumenGlslDeclarations {
    static final int NO_TOKEN = -1;
    private static final int NO_LAYOUT_VALUE = -1;
    private static final String UNSIGNED_LITERAL_SUFFIX = "[uU]$";

    enum StatementKind {
        DECLARATION,
        FUNCTION,
        OTHER
    }

    record Statement(int from, int to, List<Integer> significant) {
    }

    record Declarator(int nameIndex, String name, String arraySuffix, int to) {
    }

    record ParsedStatement(StatementKind kind, Statement statement, Set<String> qualifiers, int layoutFrom,
            int layoutTo, String type, List<Declarator> declarators, int prefixEnd, int functionNameIndex,
            boolean isDefinition) {
        boolean hasQualifier(String qualifier) {
            return this.qualifiers.contains(qualifier);
        }

        boolean hasLayout() {
            return this.layoutFrom != NO_TOKEN;
        }
    }

    private LumenGlslDeclarations() {
    }

    static List<ParsedStatement> parse(List<Token> tokens) {
        List<ParsedStatement> parsedStatements = new ArrayList<>();
        for (Statement statement : LumenGlslStatementSplitter.splitTopLevelStatements(tokens)) {
            parsedStatements.add(LumenGlslDeclarationParser.parse(tokens, statement));
        }
        return parsedStatements;
    }

    static int layoutIntegerValue(List<Token> tokens, int layoutFrom, int layoutTo, String key) {
        for (int i = layoutFrom; i <= layoutTo; i++) {
            if (!tokens.get(i).isIdentifier(key)) {
                continue;
            }
            int equalsSign = LumenGlslLexer.nextSignificant(tokens, i + 1);
            if (!tokens.get(equalsSign).isPunctuation("=")) {
                continue;
            }
            Token value = tokens.get(LumenGlslLexer.nextSignificant(tokens, equalsSign + 1));
            if (value.kind() == LumenGlslLexer.Kind.NUMBER) {
                return parseLayoutInteger(value.text());
            }
        }
        return NO_LAYOUT_VALUE;
    }

    static boolean layoutContains(List<Token> tokens, int layoutFrom, int layoutTo, String identifier) {
        if (layoutFrom == NO_TOKEN) {
            return false;
        }
        for (int i = layoutFrom; i <= layoutTo; i++) {
            if (tokens.get(i).isIdentifier(identifier)) {
                return true;
            }
        }
        return false;
    }

    private static int parseLayoutInteger(String literal) {
        try {
            return Integer.decode(literal.replaceAll(UNSIGNED_LITERAL_SUFFIX, ""));
        } catch (NumberFormatException malformedLiteral) {
            return NO_LAYOUT_VALUE;
        }
    }
}

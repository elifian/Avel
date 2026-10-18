package dev.elifian.avel.common.glsl.transform.parse;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class AvelGlslDeclarations {
    static final int NO_TOKEN = -1;
    private static final int NO_LAYOUT_VALUE = -1;
    private static final String UNSIGNED_LITERAL_SUFFIX = "[uU]$";

    public enum StatementKind {
        DECLARATION, FUNCTION, OTHER
    }

    public record Statement(int from, int to, List<Integer> significant) {
    }

    public record Declarator(int nameIndex, String name, String arraySuffix, boolean hasInitializer, int to) {
    }

    public record ParsedStatement(StatementKind kind, Statement statement, Set<String> qualifiers, int layoutFrom, int layoutTo, String type, List<Declarator> declarators, int prefixEnd, int functionNameIndex, boolean isDefinition) {
        public boolean hasQualifier(String qualifier) {
            return this.qualifiers.contains(qualifier);
        }

        public boolean hasLayout() {
            return this.layoutFrom != NO_TOKEN;
        }
    }

    private AvelGlslDeclarations() {
    }

    public static List<ParsedStatement> parse(List<Token> tokens) {
        List<ParsedStatement> parsedStatements = new ArrayList<>();
        for (Statement statement : AvelGlslStatementSplitter.splitTopLevelStatements(tokens)) {
            parsedStatements.add(AvelGlslDeclarationParser.parse(tokens, statement));
        }
        return parsedStatements;
    }

    public static List<ParsedStatement> parseCode(List<Token> tokens) {
        List<ParsedStatement> parsedStatements = new ArrayList<>();
        for (Statement statement : AvelGlslCodeStatements.splitCodeStatements(tokens)) {
            parsedStatements.add(AvelGlslDeclarationParser.parse(tokens, statement));
        }
        return parsedStatements;
    }

    public static int layoutIntegerValue(List<Token> tokens, int layoutFrom, int layoutTo, String key) {
        for (int i = layoutFrom; i <= layoutTo; i++) {
            if (!tokens.get(i).isIdentifier(key)) continue;
            int equalsSign = AvelGlslLexer.nextSignificant(tokens, i + 1);
            if (!tokens.get(equalsSign).isPunctuation("=")) continue;
            Token value = tokens.get(AvelGlslLexer.nextSignificant(tokens, equalsSign + 1));
            if (value.kind() == AvelGlslLexer.Kind.NUMBER) return parseLayoutInteger(value.text());
        }
        return NO_LAYOUT_VALUE;
    }

    public static boolean layoutContains(List<Token> tokens, int layoutFrom, int layoutTo, String identifier) {
        if (layoutFrom == NO_TOKEN) return false;
        for (int i = layoutFrom; i <= layoutTo; i++) {
            if (tokens.get(i).isIdentifier(identifier)) return true;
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

package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class AvelPrecisionQualifiers {
    private static final Set<String> PRECISIONS = Set.of("lowp", "mediump", "highp");
    private static final Pattern PRECISION_WORD = Pattern.compile("\\b(lowp|mediump|highp)\\b");

    private AvelPrecisionQualifiers() {
    }

    public static void strip(List<Token> tokens) {
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = tokens.get(i);
            if (token.kind() == Kind.PREPROCESSOR) {
                AvelPreprocessorLines.rewriteDefinitionBody(tokens, i, body -> PRECISION_WORD.matcher(body).replaceAll(""));
            } else if (isPrecisionStatement(tokens, i)) {
                int semicolon = statementEnd(tokens, i);
                AvelPreprocessorLines.blank(tokens, i, semicolon);
                i = semicolon;
            } else if (token.kind() == Kind.IDENTIFIER && PRECISIONS.contains(token.text())) {
                AvelPreprocessorLines.blank(tokens, i, i);
            }
        }
    }

    private static boolean isPrecisionStatement(List<Token> tokens, int index) {
        if (!tokens.get(index).isIdentifier("precision")) return false;
        Token next = tokens.get(AvelGlslLexer.nextSignificant(tokens, index + 1));
        return next.kind() == Kind.IDENTIFIER && PRECISIONS.contains(next.text());
    }

    private static int statementEnd(List<Token> tokens, int from) {
        int endOfSource = tokens.size() - 1;
        int index = from;
        while (index < endOfSource && !tokens.get(index).isPunctuation(";")) index++;
        return index;
    }
}

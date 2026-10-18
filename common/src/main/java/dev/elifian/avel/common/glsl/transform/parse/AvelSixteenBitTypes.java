package dev.elifian.avel.common.glsl.transform.parse;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AvelSixteenBitTypes {
    private static final Pattern TYPE_NAME = Pattern.compile("\\b(?:(float|int|uint)16_t|([fiu])16(vec[2-4]|mat[2-4](?:x[2-4])?))\\b");
    private static final Pattern LITERAL_SUFFIX = Pattern.compile("(?:(hf|HF)|(us|US)|(s|S))$");

    private AvelSixteenBitTypes() {
    }

    public static void widen(List<Token> tokens) {
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            String widened = switch (token.kind()) {
                case IDENTIFIER, PREPROCESSOR -> widenedTypes(token.text());
                case NUMBER -> widenedLiteral(token.text());
                default -> token.text();
            };
            if (!widened.equals(token.text())) tokens.set(i, new Token(token.kind(), widened));
        }
    }

    private static String widenedTypes(String text) {
        return TYPE_NAME.matcher(text).replaceAll(AvelSixteenBitTypes::widenedType);
    }

    private static String widenedType(MatchResult match) {
        if (match.group(1) != null) return match.group(1);
        String prefix = match.group(2).equals("f") ? "" : match.group(2);
        return prefix + match.group(3);
    }

    private static String widenedLiteral(String literal) {
        Matcher suffix = LITERAL_SUFFIX.matcher(literal);
        if (!suffix.find()) return literal;
        String unsuffixed = literal.substring(0, suffix.start());
        return suffix.group(2) != null ? unsuffixed + "u" : unsuffixed;
    }
}

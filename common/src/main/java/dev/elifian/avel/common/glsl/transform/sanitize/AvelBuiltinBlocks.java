package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.List;

public final class AvelBuiltinBlocks {
    private static final String PER_VERTEX = "gl_PerVertex";

    private AvelBuiltinBlocks() {
    }

    public static void dropOutputRedeclarations(List<Token> tokens) {
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            if (!tokens.get(i).isIdentifier("out")) continue;
            int block = AvelGlslLexer.nextSignificant(tokens, i + 1);
            if (!tokens.get(block).isIdentifier(PER_VERTEX)) continue;
            int semicolon = block;
            int depth = 0;
            while (semicolon < endOfSource && (depth > 0 || !tokens.get(semicolon).isPunctuation(";"))) {
                Token token = tokens.get(semicolon);
                if (token.isPunctuation("{")) depth++;
                else if (token.isPunctuation("}")) depth--;
                semicolon++;
            }
            AvelPreprocessorLines.blank(tokens, i, semicolon);
            i = semicolon;
        }
    }
}

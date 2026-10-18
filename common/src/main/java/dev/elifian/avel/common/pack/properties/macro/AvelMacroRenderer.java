package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import java.util.List;

final class AvelMacroRenderer {
    private static final String SEPARATOR_PUNCTUATORS = "()[],;.";

    private AvelMacroRenderer() {
    }

    static String render(List<Token> tokens, String original) {
        StringBuilder rendered = new StringBuilder();
        Token previous = null;
        for (Token token : tokens) {
            if (previous != null) {
                appendGap(rendered, previous, token, original);
            }
            rendered.append(token.text);
            previous = token;
        }
        return rendered.toString();
    }

    private static void appendGap(StringBuilder rendered, Token previous, Token next, String original) {
        if (hasOriginalGapBetween(previous, next, original)) {
            appendSourceGap(rendered, original, previous.end(), next.start);
        } else if (wouldMergeWithoutSpace(previous, next)) {
            rendered.append(' ');
        }
    }

    private static void appendSourceGap(StringBuilder rendered, String original, int from, int to) {
        for (int i = from; i < to; i++) {
            if (!Character.isWhitespace(original.charAt(i))) {
                rendered.append(' ');
                return;
            }
        }
        rendered.append(original, from, to);
    }

    private static boolean hasOriginalGapBetween(Token previous, Token next, String original) {
        return original != null && previous.isFromSource() && next.isFromSource() && next.start >= previous.end();
    }

    private static boolean wouldMergeWithoutSpace(Token previous, Token next) {
        if (previous.isWord() && next.isWord()) return true;
        if (previous.isPunctuator() && next.isPunctuator()) return !isSeparator(previous) && !isSeparator(next);
        return false;
    }

    private static boolean isSeparator(Token punctuator) {
        return punctuator.text.length() == 1 && SEPARATOR_PUNCTUATORS.indexOf(punctuator.text.charAt(0)) >= 0;
    }
}

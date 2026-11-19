package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AvelPreprocessorLines {
    private static final Pattern DEFINE_DIRECTIVE = Pattern.compile("^#[ \\t]*define[ \\t]+(\\w+)");
    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("^#[ \\t]*version[ \\t]+(\\d+)");
    private static final Pattern EXTENSION_DIRECTIVE = Pattern.compile("^#[ \\t]*extension[ \\t]+(\\w+)[ \\t]*:[ \\t]*(\\w+)");
    private static final int NO_VERSION = 0;

    private AvelPreprocessorLines() {
    }

    static int declaredVersion(List<Token> tokens) {
        for (Token token : tokens) {
            if (token.kind() != Kind.PREPROCESSOR) continue;
            Matcher version = VERSION_DIRECTIVE.matcher(token.text());
            if (version.find()) return Integer.parseInt(version.group(1));
        }
        return NO_VERSION;
    }

    /** Extensions the source turns on with {@code enable}, {@code require} or {@code warn}, wherever the directive stands. */
    static Set<String> enabledExtensions(List<Token> tokens) {
        Set<String> extensions = new HashSet<>();
        for (Token token : tokens) {
            if (token.kind() != Kind.PREPROCESSOR) continue;
            Matcher extension = EXTENSION_DIRECTIVE.matcher(token.text());
            if (extension.find() && !extension.group(2).equals("disable")) extensions.add(extension.group(1));
        }
        return extensions;
    }

    static String definedName(Token token) {
        if (token.kind() != Kind.PREPROCESSOR) return null;
        Matcher define = DEFINE_DIRECTIVE.matcher(token.text());
        return define.find() ? define.group(1) : null;
    }

    static void rewriteDefinitionBody(List<Token> tokens, int index, UnaryOperator<String> bodyRewriter) {
        String directive = tokens.get(index).text();
        Matcher define = DEFINE_DIRECTIVE.matcher(directive);
        if (!define.find()) return;
        String rewritten = directive.substring(0, define.end()) + bodyRewriter.apply(directive.substring(define.end()));
        if (!rewritten.equals(directive)) tokens.set(index, new Token(Kind.PREPROCESSOR, rewritten));
    }

    static void blank(List<Token> tokens, int from, int to) {
        for (int i = from; i <= to; i++) {
            long newlines = tokens.get(i).text().chars()
                    .filter(character -> character == '\n')
                    .count();
            tokens.set(i, new Token(Kind.WHITESPACE, newlines == 0 ? " " : "\n".repeat((int) newlines)));
        }
    }
}

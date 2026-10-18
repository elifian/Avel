package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class AvelTrigonometry {
    public static final String REDUCED_SINE = "avel_sin";
    public static final String REDUCED_COSINE = "avel_cos";
    public static final String LATTICE_HASH = "avel_hash";
    private static final String PRECISE = "precise";
    private static final Map<String, String> REDUCED_NAMES = Map.of("sin", REDUCED_SINE, "cos", REDUCED_COSINE);
    private static final double GOLDBERG_SCALE = 43758.5453;
    private static final double GOLDBERG_TOLERANCE = 0.01;
    private static final Pattern DECIMAL_LITERAL = Pattern.compile("^(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?[fF]?$");
    private static final Set<String> EXPRESSION_KEYWORDS = Set.of("return", "else", "case", "do");
    private static final Set<String> LITERAL_VECTORS = Set.of("vec2", "vec3", "vec4");
    private static final Set<String> LITERAL_PUNCTUATION = Set.of("(", ")", ",", "-", "+");

    private AvelTrigonometry() {
    }

    public static void reduce(List<Token> tokens) {
        Set<String> owned = ownedNames(tokens);
        if (!owned.contains("sin")) replaceLatticeHashes(tokens);
        markHashes(tokens);
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = tokens.get(i);
            if (token.kind() == Kind.PREPROCESSOR) {
                AvelPreprocessorLines.rewriteDefinitionBody(tokens, i, body -> reduceBody(body, owned));
            } else if (isReducedCall(tokens, i, owned)) {
                tokens.set(i, new Token(Kind.IDENTIFIER, REDUCED_NAMES.get(token.text())));
            }
        }
    }

    private static String reduceBody(String body, Set<String> owned) {
        String reduced = body;
        for (Map.Entry<String, String> name : REDUCED_NAMES.entrySet()) {
            if (!owned.contains(name.getKey())) {
                reduced = reduced.replaceAll("(?<![\\w.])" + name.getKey() + "(?=\\s*\\()", name.getValue());
            }
        }
        return reduced;
    }

    private static Set<String> ownedNames(List<Token> tokens) {
        Set<String> owned = new HashSet<>();
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = tokens.get(i);
            String defined = AvelPreprocessorLines.definedName(token);
            if (defined != null && REDUCED_NAMES.containsKey(defined)) {
                owned.add(defined);
            } else if (isCallOf(tokens, i) && REDUCED_NAMES.containsKey(token.text()) && isDeclaration(tokens, i)) {
                owned.add(token.text());
            }
        }
        return owned;
    }

    private static boolean isReducedCall(List<Token> tokens, int index, Set<String> owned) {
        Token token = tokens.get(index);
        if (!REDUCED_NAMES.containsKey(token.text()) || owned.contains(token.text()) || !isCallOf(tokens, index)) {
            return false;
        }
        int previous = previousSignificant(tokens, index);
        return previous < 0 || !tokens.get(previous).isPunctuation(".");
    }

    private static boolean isCallOf(List<Token> tokens, int index) {
        return tokens.get(index).kind() == Kind.IDENTIFIER && tokens.get(AvelGlslLexer.nextSignificant(tokens, index + 1)).isPunctuation("(");
    }

    private static boolean isDeclaration(List<Token> tokens, int index) {
        int previous = previousSignificant(tokens, index);
        return previous >= 0 && tokens.get(previous).kind() == Kind.IDENTIFIER && !EXPRESSION_KEYWORDS.contains(tokens.get(previous).text());
    }

    private static int previousSignificant(List<Token> tokens, int index) {
        int previous = index - 1;
        while (previous >= 0 && tokens.get(previous).isTrivia()) previous--;
        return previous;
    }

    private static int previousMatchingOpen(List<Token> tokens, int closeIndex) {
        int depth = 0;
        for (int i = closeIndex; i >= 0; i--) {
            Token token = tokens.get(i);
            if (token.isPunctuation(")")) {
                depth++;
            } else if (token.isPunctuation("(") && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static void markHashes(List<Token> tokens) {
        List<FunctionBody> functions = functionBodies(tokens);
        Set<String> hashes = new HashSet<>();
        for (FunctionBody function : functions) {
            if (isHash(tokens, function)) hashes.add(function.name(tokens));
        }
        if (hashes.isEmpty()) {
            return;
        }
        for (int i = functions.size() - 1; i >= 0; i--) {
            FunctionBody function = functions.get(i);
            if (hashes.contains(function.name(tokens)) || callsAny(tokens, function, hashes)) {
                tokens.add(function.returnType(), new Token(Kind.WHITESPACE, " "));
                tokens.add(function.returnType(), new Token(Kind.IDENTIFIER, PRECISE));
            }
        }
    }

    private static List<FunctionBody> functionBodies(List<Token> tokens) {
        List<FunctionBody> functions = new ArrayList<>();
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            if (!tokens.get(i).isPunctuation("{")) continue;
            int close = AvelGlslLexer.matchingClose(tokens, i);
            int returnType = functionReturnType(tokens, i);
            if (returnType >= 0) functions.add(new FunctionBody(returnType, i, close));
            i = close;
        }
        return functions;
    }

    private static int functionReturnType(List<Token> tokens, int bodyOpen) {
        int parametersClose = previousSignificant(tokens, bodyOpen);
        if (parametersClose < 0 || !tokens.get(parametersClose).isPunctuation(")")) {
            return -1;
        }
        int parametersOpen = previousMatchingOpen(tokens, parametersClose);
        int name = parametersOpen < 0 ? -1 : previousSignificant(tokens, parametersOpen);
        int returnType = name < 0 ? -1 : previousSignificant(tokens, name);
        return returnType >= 0 && tokens.get(name).kind() == Kind.IDENTIFIER && tokens.get(returnType).kind() == Kind.IDENTIFIER && !tokens.get(returnType).isIdentifier("void") ? returnType : -1;
    }

    private static boolean isHash(List<Token> tokens, FunctionBody function) {
        int fractions = 0;
        boolean hasSine = false;
        for (int i = function.open(); i < function.close(); i++) {
            Token token = tokens.get(i);
            if (token.isIdentifier("fract") && isCallOf(tokens, i)) fractions++;
            else if (token.isIdentifier("sin") && isCallOf(tokens, i)) hasSine = true;
        }
        return fractions >= 2 || fractions == 1 && hasSine;
    }

    private static boolean callsAny(List<Token> tokens, FunctionBody function, Set<String> names) {
        for (int i = function.open(); i < function.close(); i++) {
            if (tokens.get(i).kind() == Kind.IDENTIFIER && names.contains(tokens.get(i).text()) && isCallOf(tokens, i)) {
                return true;
            }
        }
        return false;
    }

    private static void replaceLatticeHashes(List<Token> tokens) {
        int endOfSource = tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            if (tokens.get(i).isIdentifier("fract") && isCallOf(tokens, i) && !isDeclaration(tokens, i)) {
                replaceLatticeHash(tokens, i);
            }
        }
    }

    private static void replaceLatticeHash(List<Token> tokens, int fract) {
        int endOfSource = tokens.size() - 1;
        int fractOpen = AvelGlslLexer.nextSignificant(tokens, fract + 1);
        int sine = AvelGlslLexer.nextSignificant(tokens, fractOpen + 1);
        int sineOpen = AvelGlslLexer.nextSignificant(tokens, sine + 1);
        int dot = AvelGlslLexer.nextSignificant(tokens, sineOpen + 1);
        int dotOpen = AvelGlslLexer.nextSignificant(tokens, dot + 1);
        boolean isSineOfDot = tokens.get(sine).isIdentifier("sin") && tokens.get(sineOpen).isPunctuation("(") && tokens.get(dot).isIdentifier("dot") && tokens.get(dotOpen).isPunctuation("(");
        if (!isSineOfDot) {
            return;
        }
        int dotClose = AvelGlslLexer.matchingClose(tokens, dotOpen);
        int sineClose = AvelGlslLexer.matchingClose(tokens, sineOpen);
        int fractClose = AvelGlslLexer.matchingClose(tokens, fractOpen);
        int comma = topLevelComma(tokens, dotOpen, dotClose);
        if (dotClose >= endOfSource || sineClose >= endOfSource || fractClose >= endOfSource || comma < 0) {
            return;
        }
        int times = AvelGlslLexer.nextSignificant(tokens, sineClose + 1);
        int scale = AvelGlslLexer.nextSignificant(tokens, times + 1);
        boolean hasShape = AvelGlslLexer.nextSignificant(tokens, dotClose + 1) == sineClose && tokens.get(times).isPunctuation("*") && isGoldbergScale(tokens.get(scale)) && AvelGlslLexer.nextSignificant(tokens, scale + 1) == fractClose;
        if (!hasShape || !isLiteralVector(tokens, comma + 1, dotClose)) {
            return;
        }
        tokens.set(fract, new Token(Kind.IDENTIFIER, LATTICE_HASH));
        AvelPreprocessorLines.blank(tokens, sine, dotOpen);
        AvelPreprocessorLines.blank(tokens, comma, fractClose - 1);
    }

    private static int topLevelComma(List<Token> tokens, int open, int close) {
        int depth = 0;
        for (int i = open + 1; i < close; i++) {
            Token token = tokens.get(i);
            if (token.isPunctuation("(") || token.isPunctuation("[")) {
                depth++;
            } else if (token.isPunctuation(")") || token.isPunctuation("]")) {
                depth--;
            } else if (depth == 0 && token.isPunctuation(",")) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isGoldbergScale(Token token) {
        return token.kind() == Kind.NUMBER && DECIMAL_LITERAL.matcher(token.text()).matches() && Math.abs(Double.parseDouble(token.text().replaceAll("[fF]$", "")) - GOLDBERG_SCALE) < GOLDBERG_TOLERANCE;
    }

    private static boolean isLiteralVector(List<Token> tokens, int from, int to) {
        boolean hasNumber = false;
        for (int i = from; i < to; i++) {
            Token token = tokens.get(i);
            if (token.isTrivia()) continue;
            if (token.kind() == Kind.NUMBER) {
                hasNumber = true;
            } else if (token.kind() == Kind.IDENTIFIER ? !LITERAL_VECTORS.contains(token.text()) : !LITERAL_PUNCTUATION.contains(token.text())) {
                return false;
            }
        }
        return hasNumber;
    }

    private record FunctionBody(int returnType, int open, int close) {
        String name(List<Token> tokens) {
            return tokens.get(AvelGlslLexer.nextSignificant(tokens, this.returnType + 1)).text();
        }
    }
}

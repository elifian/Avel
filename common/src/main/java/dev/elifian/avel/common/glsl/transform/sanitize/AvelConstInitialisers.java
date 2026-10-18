package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AvelConstInitialisers {
    private static final Set<String> UNFOLDABLE_BUILTINS = Set.of("sinh", "cosh", "tanh", "asinh", "acosh", "atanh", "fma", "frexp", "ldexp", "modf", "inverse", "transpose", "determinant", "floatBitsToInt", "floatBitsToUint", "intBitsToFloat", "uintBitsToFloat", "packUnorm2x16", "packUnorm4x8", "packSnorm2x16", "packSnorm4x8", "unpackUnorm2x16", "unpackUnorm4x8", "unpackSnorm2x16", "unpackSnorm4x8", "packHalf2x16", "unpackHalf2x16", "bitCount", "findLSB", "findMSB", "bitfieldExtract", "bitfieldInsert", "bitfieldReverse", "noise1", "noise2", "noise3", "noise4", AvelTrigonometry.REDUCED_SINE, AvelTrigonometry.REDUCED_COSINE, AvelTrigonometry.LATTICE_HASH);
    private static final List<String> UNFOLDABLE_PREFIXES = List.of("texture", "texel", "image", "atomic", "interpolateAt", "shadow");
    private static final List<String> FOLDABLE_BUILTIN_VARIABLES = List.of("gl_Max", "gl_Min");
    private static final String BUILTIN_VARIABLE_PREFIX = "gl_";

    private final List<Token> tokens;
    private final Set<String> userFunctions = new HashSet<>();
    private final Set<String> nonConstants = new HashSet<>();

    private AvelConstInitialisers(List<Token> tokens) {
        this.tokens = tokens;
    }

    public static void demote(List<Token> tokens) {
        AvelConstInitialisers initialisers = new AvelConstInitialisers(tokens);
        List<ParsedStatement> topLevel = AvelGlslDeclarations.parse(tokens);
        initialisers.collectGlobalNames(topLevel);
        initialisers.demoteGlobals(topLevel);
        initialisers.demoteLocals(topLevel);
    }

    private void collectGlobalNames(List<ParsedStatement> topLevel) {
        for (ParsedStatement parsed : topLevel) {
            if (parsed.kind() == StatementKind.FUNCTION) {
                this.userFunctions.add(this.tokens.get(parsed.functionNameIndex()).text());
            } else if (parsed.kind() == StatementKind.DECLARATION && !parsed.hasQualifier("const")) {
                addNames(parsed, this.nonConstants);
            }
        }
    }

    private void demoteGlobals(List<ParsedStatement> topLevel) {
        for (ParsedStatement parsed : topLevel) {
            if (parsed.kind() == StatementKind.DECLARATION && parsed.hasQualifier("const")) {
                demoteIfNotConstant(parsed, this.nonConstants);
            }
        }
    }

    private void demoteLocals(List<ParsedStatement> topLevel) {
        List<ParsedStatement> code = AvelGlslDeclarations.parseCode(this.tokens);
        int next = 0;
        for (ParsedStatement function : topLevel) {
            if (function.kind() != StatementKind.FUNCTION || !function.isDefinition()) continue;
            Set<String> locals = new HashSet<>(this.nonConstants);
            locals.addAll(parameterNames(function.functionNameIndex()));
            int open = AvelGlslLexer.nextSignificant(this.tokens, function.functionNameIndex() + 1);
            int bodyFrom = AvelGlslLexer.nextSignificant(this.tokens, AvelGlslLexer.matchingClose(this.tokens, open) + 1);
            int bodyTo = function.statement().to();
            while (next < code.size() && code.get(next).statement().from() < bodyFrom) next++;
            for (; next < code.size() && code.get(next).statement().from() <= bodyTo; next++) {
                ParsedStatement parsed = code.get(next);
                if (parsed.kind() != StatementKind.DECLARATION) continue;
                if (parsed.hasQualifier("const")) {
                    if (!demoteIfNotConstant(parsed, locals)) {
                        parsed.declarators().forEach(declarator -> locals.remove(declarator.name()));
                    }
                } else {
                    addNames(parsed, locals);
                }
            }
        }
    }

    private boolean demoteIfNotConstant(ParsedStatement parsed, Set<String> nonConstantNames) {
        boolean isConstant = true;
        for (Declarator declarator : parsed.declarators()) {
            isConstant &= !declarator.hasInitializer() || !isNonConstant(initializerStart(declarator), declarator.to(), nonConstantNames);
        }
        if (isConstant) return false;
        for (int index : parsed.statement().significant()) {
            if (this.tokens.get(index).isIdentifier("const")) {
                AvelPreprocessorLines.blank(this.tokens, index, index);
                break;
            }
        }
        addNames(parsed, nonConstantNames);
        return true;
    }

    private int initializerStart(Declarator declarator) {
        int index = declarator.nameIndex() + 1;
        while (!this.tokens.get(index).isPunctuation("=")) index++;
        return index + 1;
    }

    private boolean isNonConstant(int from, int to, Set<String> nonConstantNames) {
        for (int i = from; i <= to; i++) {
            Token token = this.tokens.get(i);
            if (token.kind() != Kind.IDENTIFIER || isMember(i)) continue;
            String name = token.text();
            boolean isCall = this.tokens.get(AvelGlslLexer.nextSignificant(this.tokens, i + 1)).isPunctuation("(");
            if (isCall ? isNonConstantCall(name) : isNonConstantVariable(name, nonConstantNames)) return true;
        }
        return false;
    }

    private boolean isMember(int index) {
        for (int i = index - 1; i >= 0; i--) {
            Token previous = this.tokens.get(i);
            if (!previous.isTrivia()) return previous.isPunctuation(".");
        }
        return false;
    }

    private boolean isNonConstantCall(String name) {
        return this.userFunctions.contains(name) || UNFOLDABLE_BUILTINS.contains(name) || UNFOLDABLE_PREFIXES.stream().anyMatch(name::startsWith);
    }

    private static boolean isNonConstantVariable(String name, Set<String> nonConstantNames) {
        if (name.startsWith(BUILTIN_VARIABLE_PREFIX)) {
            return FOLDABLE_BUILTIN_VARIABLES.stream().noneMatch(name::startsWith);
        }
        return nonConstantNames.contains(name);
    }

    private List<String> parameterNames(int functionNameIndex) {
        int open = AvelGlslLexer.nextSignificant(this.tokens, functionNameIndex + 1);
        int close = AvelGlslLexer.matchingClose(this.tokens, open);
        List<String> names = new ArrayList<>();
        String lastName = null;
        int depth = 0;
        for (int i = open + 1; i <= close; i++) {
            Token token = this.tokens.get(i);
            if (token.isPunctuation("[")) {
                depth++;
            } else if (token.isPunctuation("]")) {
                depth--;
            } else if (depth == 0 && token.kind() == Kind.IDENTIFIER) {
                lastName = token.text();
            } else if (depth == 0 && (token.isPunctuation(",") || i == close) && lastName != null) {
                names.add(lastName);
                lastName = null;
            }
        }
        return names;
    }

    private static void addNames(ParsedStatement parsed, Set<String> names) {
        for (Declarator declarator : parsed.declarators()) names.add(declarator.name());
    }
}

package dev.elifian.avel.common.glsl.transform.sanitize;

import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.StatementKind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Kind;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelReservedNames {
    private static final int NEVER_A_KEYWORD = Integer.MAX_VALUE;
    private static final int NOT_A_CALL = -1;
    private static final String LEGACY_LOOKUP_PREFIX = "texture";
    private static final Map<String, Integer> KEYWORD_SINCE = keywordSince();
    private static final Map<String, Set<String>> KEYWORD_EXTENSIONS = keywordExtensions();
    private static final Map<String, Set<Integer>> BUILTIN_ARITIES = builtinArities();

    private final List<Token> tokens;
    private final int packVersion;
    private final Set<String> extensions;
    private final Map<String, Set<Integer>> shadowedBuiltins = new HashMap<>();

    private AvelReservedNames(List<Token> tokens) {
        this.tokens = tokens;
        this.packVersion = AvelPreprocessorLines.declaredVersion(tokens);
        this.extensions = AvelPreprocessorLines.enabledExtensions(tokens);
    }

    public static void rename(List<Token> tokens) {
        new AvelReservedNames(tokens).renameAll();
    }

    private void renameAll() {
        collectShadowedBuiltins();
        int endOfSource = this.tokens.size() - 1;
        for (int i = 0; i < endOfSource; i++) {
            Token token = this.tokens.get(i);
            if (token.kind() == Kind.PREPROCESSOR) {
                AvelPreprocessorLines.rewriteDefinitionBody(this.tokens, i, this::renamedBody);
            } else if (token.isIdentifier("layout") && isCall(this.tokens, i)) {
                i = AvelGlslLexer.matchingClose(this.tokens, AvelGlslLexer.nextSignificant(this.tokens, i + 1));
            } else if (token.kind() == Kind.IDENTIFIER) {
                String renamed = renamedIdentifier(this.tokens, i);
                if (renamed != null) this.tokens.set(i, new Token(Kind.IDENTIFIER, renamed));
            }
        }
    }

    private void collectShadowedBuiltins() {
        Set<String> macros = definedMacros();
        for (ParsedStatement parsed : AvelGlslDeclarations.parse(this.tokens)) {
            if (parsed.kind() != StatementKind.FUNCTION) continue;
            String name = this.tokens.get(parsed.functionNameIndex()).text();
            int arity = argumentCount(this.tokens, parsed.functionNameIndex());
            Set<Integer> builtinArities = BUILTIN_ARITIES.get(name);
            if (builtinArities != null && builtinArities.contains(arity) && !macros.contains(name)) {
                this.shadowedBuiltins.computeIfAbsent(name, key -> new HashSet<>()).add(arity);
            }
        }
    }

    private Set<String> definedMacros() {
        Set<String> macros = new HashSet<>();
        for (Token token : this.tokens) {
            String name = AvelPreprocessorLines.definedName(token);
            if (name != null) macros.add(name);
        }
        return macros;
    }

    private String renamedBody(String body) {
        List<Token> bodyTokens = AvelGlslLexer.tokenize(body);
        StringBuilder rewritten = new StringBuilder(body.length() + 16);
        for (int i = 0; i < bodyTokens.size() - 1; i++) {
            Token token = bodyTokens.get(i);
            String renamed = token.kind() == Kind.IDENTIFIER ? renamedIdentifier(bodyTokens, i) : null;
            rewritten.append(renamed == null ? token.text() : renamed);
        }
        return rewritten.toString();
    }

    private String renamedIdentifier(List<Token> source, int index) {
        String name = source.get(index).text();
        Integer keywordSince = KEYWORD_SINCE.get(name);
        boolean isLegacyLookup = name.startsWith(LEGACY_LOOKUP_PREFIX) && isCall(source, index);
        boolean isReservedHere = keywordSince != null && this.packVersion < keywordSince && !isLegacyLookup && !this.isKeywordByExtension(name);
        Set<Integer> shadowedArities = this.shadowedBuiltins.get(name);
        boolean isShadowedCall = shadowedArities != null && (!isCall(source, index) || shadowedArities.contains(argumentCount(source, index)));
        return isReservedHere || isShadowedCall ? AvelGlslTransformer.RENAMED_PREFIX + name : null;
    }

    private boolean isKeywordByExtension(String name) {
        for (String extension : KEYWORD_EXTENSIONS.getOrDefault(name, Set.of())) {
            if (this.extensions.contains(extension)) return true;
        }
        return false;
    }

    private static boolean isCall(List<Token> source, int nameIndex) {
        return source.get(AvelGlslLexer.nextSignificant(source, nameIndex + 1)).isPunctuation("(");
    }

    private static int argumentCount(List<Token> source, int nameIndex) {
        int open = AvelGlslLexer.nextSignificant(source, nameIndex + 1);
        if (!source.get(open).isPunctuation("(")) return NOT_A_CALL;
        int close = AvelGlslLexer.matchingClose(source, open);
        int commas = 0;
        int depth = 0;
        boolean hasArgument = false;
        for (int i = open + 1; i < close; i++) {
            Token token = source.get(i);
            if (token.isTrivia()) continue;
            hasArgument |= !token.isIdentifier("void");
            if (token.isPunctuation("(") || token.isPunctuation("[") || token.isPunctuation("{")) depth++;
            else if (token.isPunctuation(")") || token.isPunctuation("]") || token.isPunctuation("}")) depth--;
            else if (depth == 0 && token.isPunctuation(",")) commas++;
        }
        return hasArgument ? commas + 1 : 0;
    }

    private static Map<String, Integer> keywordSince() {
        Map<String, Integer> since = new HashMap<>();
        putAll(since, NEVER_A_KEYWORD, "sampler", "samplerShadow", "subpassInput", "subpassInputMS", "isubpassInput", "isubpassInputMS", "usubpassInput", "usubpassInputMS");
        putAll(since, NEVER_A_KEYWORD, "texture1D", "texture2D", "texture3D", "textureCube", "texture2DRect", "texture1DArray", "texture2DArray", "textureCubeArray", "texture2DMS", "texture2DMSArray", "textureBuffer");
        putAll(since, NEVER_A_KEYWORD, "common", "partition", "active", "asm", "class", "union", "enum", "typedef", "template", "this", "goto", "inline", "noinline", "public", "static", "extern", "external", "interface", "long", "short", "half", "fixed", "unsigned", "superp", "input", "output", "filter", "sizeof", "cast", "namespace", "using", "resource");
        putAll(since, 400, "sample", "patch", "subroutine", "precise", "double", "dvec2", "dvec3", "dvec4", "dmat2", "dmat3", "dmat4", "dmat2x2", "dmat2x3", "dmat2x4", "dmat3x2", "dmat3x3", "dmat3x4", "dmat4x2", "dmat4x3", "dmat4x4");
        putAll(since, 420, "coherent", "restrict", "readonly", "writeonly", "volatile", "atomic_uint");
        putAll(since, 430, "buffer", "shared");
        return Map.copyOf(since);
    }

    /** Extensions that make a later-version keyword a keyword in an older {@code #version}, as drivers accept them. */
    private static Map<String, Set<String>> keywordExtensions() {
        Map<String, Set<String>> extensions = new HashMap<>();
        addExtensions(extensions, Set.of("GL_ARB_shader_image_load_store", "GL_EXT_shader_image_load_store", "GL_ARB_shader_storage_buffer_object"), "coherent", "restrict", "readonly", "writeonly", "volatile");
        addExtensions(extensions, Set.of("GL_ARB_shader_storage_buffer_object"), "buffer");
        addExtensions(extensions, Set.of("GL_ARB_compute_shader"), "shared");
        addExtensions(extensions, Set.of("GL_ARB_shader_atomic_counters"), "atomic_uint");
        addExtensions(extensions, Set.of("GL_ARB_gpu_shader5"), "precise", "sample");
        addExtensions(extensions, Set.of("GL_ARB_sample_shading"), "sample");
        addExtensions(extensions, Set.of("GL_ARB_tessellation_shader"), "patch");
        addExtensions(extensions, Set.of("GL_ARB_shader_subroutine"), "subroutine");
        addExtensions(extensions, Set.of("GL_ARB_gpu_shader_fp64"), "double", "dvec2", "dvec3", "dvec4", "dmat2", "dmat3", "dmat4", "dmat2x2", "dmat2x3", "dmat2x4", "dmat3x2", "dmat3x3", "dmat3x4", "dmat4x2", "dmat4x3", "dmat4x4");
        return Map.copyOf(extensions);
    }

    private static void addExtensions(Map<String, Set<String>> extensions, Set<String> names, String... keywords) {
        for (String keyword : keywords) extensions.merge(keyword, names, (earlier, added) -> {
            Set<String> merged = new HashSet<>(earlier);
            merged.addAll(added);
            return Set.copyOf(merged);
        });
    }

    private static void putAll(Map<String, Integer> since, int version, String... names) {
        for (String name : names) since.put(name, version);
    }

    private static Map<String, Set<Integer>> builtinArities() {
        Map<String, Set<Integer>> arities = new HashMap<>();
        addArity(arities, 1, "radians", "degrees", "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh", "exp", "log", "exp2", "log2", "sqrt", "inversesqrt", "abs", "sign", "floor", "trunc", "round", "roundEven", "ceil", "fract", "isnan", "isinf", "length", "normalize");
        addArity(arities, 1, "dFdx", "dFdy", "fwidth", "dFdxFine", "dFdyFine", "dFdxCoarse", "dFdyCoarse", "fwidthFine", "fwidthCoarse", "any", "all", "not", "transpose", "determinant", "inverse");
        addArity(arities, 1, "floatBitsToInt", "floatBitsToUint", "intBitsToFloat", "uintBitsToFloat", "packUnorm2x16", "packSnorm2x16", "packUnorm4x8", "packSnorm4x8", "unpackUnorm2x16", "unpackSnorm2x16", "unpackUnorm4x8", "unpackSnorm4x8", "packHalf2x16", "unpackHalf2x16");
        addArity(arities, 1, "bitCount", "findLSB", "findMSB", "bitfieldReverse", "noise1", "noise2", "noise3", "noise4");
        addArity(arities, 2, "atan", "pow", "mod", "min", "max", "step", "distance", "dot", "cross", "reflect", "ldexp", "modf", "frexp", "outerProduct", "matrixCompMult");
        addArity(arities, 2, "lessThan", "lessThanEqual", "greaterThan", "greaterThanEqual", "equal", "notEqual");
        addArity(arities, 3, "clamp", "mix", "smoothstep", "fma", "faceforward", "refract", "bitfieldExtract");
        addArity(arities, 4, "bitfieldInsert");
        return arities;
    }

    private static void addArity(Map<String, Set<Integer>> arities, int arity, String... names) {
        for (String name : names) arities.computeIfAbsent(name, key -> new HashSet<>()).add(arity);
    }
}

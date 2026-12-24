package dev.elifian.avel.common.shader.host;

import java.util.HashMap;
import java.util.Map;

/**
 * Every function a CPU uniform expression can call, with the argument counts the evaluator accepts. The operator functions
 * ({@code add(a, b)}) are what the operators of the expression syntax stand for. The evaluator and the shader checker both
 * read this list, so a script name is accepted in both or in neither.
 */
public enum AvelExpressionFunction {
    SIN("sin", 1, 1),
    COS("cos", 1, 1),
    ASIN("asin", 1, 1),
    ACOS("acos", 1, 1),
    TAN("tan", 1, 1),
    ATAN("atan", 1, 2),
    ATAN2("atan2", 2, 2),
    TORAD("torad", 1, 1),
    TODEG("todeg", 1, 1),
    RADIANS("radians", 1, 1),
    DEGREES("degrees", 1, 1),
    MIN("min", 2, Integer.MAX_VALUE),
    MAX("max", 2, Integer.MAX_VALUE),
    CLAMP("clamp", 3, 3),
    ABS("abs", 1, 1),
    FLOOR("floor", 1, 1),
    CEIL("ceil", 1, 1),
    ROUND("round", 1, 1),
    EXP("exp", 1, 1),
    EXP2("exp2", 1, 1),
    EXP10("exp10", 1, 1),
    LOG("log", 1, 2),
    LOG2("log2", 1, 1),
    LOG10("log10", 1, 1),
    SQRT("sqrt", 1, 1),
    SIGNUM("signum", 1, 1),
    SIGN("sign", 1, 1),
    FRAC("frac", 1, 1),
    FMOD("fmod", 2, 2),
    POW("pow", 2, 2),
    MIX("mix", 3, 3),
    STEP("step", 2, 2),
    EDGE("edge", 2, 2),
    SMOOTHSTEP("smoothstep", 3, 3),
    BETWEEN("between", 3, 3),
    EQUALS("equals", 2, 3),
    IN("in", 2, Integer.MAX_VALUE),
    RANDOM("random", 0, 2),
    RANDOM_INT("randomInt", 0, 2),
    TO_INT("toInt", 1, 1),
    TO_FLOAT("toFloat", 1, 1),
    VEC2("vec2", 1, 2),
    VEC3("vec3", 1, 3),
    VEC4("vec4", 1, 4),
    IVEC2("ivec2", 1, 2),
    IVEC3("ivec3", 1, 3),
    IVEC4("ivec4", 1, 4),
    BVEC2("bvec2", 1, 2),
    BVEC3("bvec3", 1, 3),
    BVEC4("bvec4", 1, 4),
    LENGTH("length", 1, 1),
    DISTANCE("distance", 2, 2),
    DOT("dot", 2, 2),
    IF("if", 3, Integer.MAX_VALUE),
    SMOOTH("smooth", 1, 4),
    NEGATE("negate", 1, 1, true),
    NOT("not", 1, 1, true),
    ADD("add", 2, 2, true),
    SUBTRACT("subtract", 2, 2, true),
    MULTIPLY("multiply", 2, 2, true),
    DIVIDE("divide", 2, 2, true),
    REMAINDER("remainder", 2, 2, true),
    NOT_EQUALS("notEquals", 2, 2, true),
    LESS_THAN("lessThan", 2, 2, true),
    LESS_THAN_OR_EQUALS("lessThanOrEquals", 2, 2, true),
    MORE_THAN("moreThan", 2, 2, true),
    MORE_THAN_OR_EQUALS("moreThanOrEquals", 2, 2, true),
    AND("and", 2, 2, true),
    OR("or", 2, 2, true);

    private static final Map<String, AvelExpressionFunction> BY_SCRIPT_NAME = new HashMap<>();

    static {
        for (AvelExpressionFunction function : values()) BY_SCRIPT_NAME.put(function.scriptName, function);
    }

    private final String scriptName;
    private final int minimumArguments;
    private final int maximumArguments;
    private final boolean isOperator;

    AvelExpressionFunction(String scriptName, int minimumArguments, int maximumArguments) {
        this(scriptName, minimumArguments, maximumArguments, false);
    }

    AvelExpressionFunction(String scriptName, int minimumArguments, int maximumArguments, boolean isOperator) {
        this.scriptName = scriptName;
        this.minimumArguments = minimumArguments;
        this.maximumArguments = maximumArguments;
        this.isOperator = isOperator;
    }

    /** Returns the function a script calls by this name, or null. */
    public static AvelExpressionFunction named(String scriptName) {
        return BY_SCRIPT_NAME.get(scriptName);
    }

    public String scriptName() {
        return this.scriptName;
    }

    public int minimumArguments() {
        return this.minimumArguments;
    }

    public int maximumArguments() {
        return this.maximumArguments;
    }

    /** Whether the function is the call form of an operator, built from the operator's own node rather than a function node. */
    public boolean isOperator() {
        return this.isOperator;
    }

    /** {@code if} takes condition and branch pairs and a final else branch, so an even count has no else. */
    public boolean acceptsArgumentCount(int count) {
        boolean isInRange = count >= this.minimumArguments && count <= this.maximumArguments;
        boolean needsElseBranch = this == IF && count % 2 == 0;
        return isInRange && !needsElseBranch;
    }
}

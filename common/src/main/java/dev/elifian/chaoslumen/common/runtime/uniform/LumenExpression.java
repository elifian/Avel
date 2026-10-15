package dev.elifian.chaoslumen.common.runtime.uniform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

public final class LumenExpression {
    private static final int MAX_VECTOR_COMPONENTS = 4;
    private static final int MATRIX_COMPONENTS = MAX_VECTOR_COMPONENTS * MAX_VECTOR_COMPONENTS;
    private static final int UNLIMITED_ARGUMENTS = Integer.MAX_VALUE;
    private static final float TRUE = 1.0F;
    private static final float FALSE = 0.0F;
    private static final float EXACT_EQUALITY = 0.0F;
    private static final float DEFAULT_SMOOTH_FADE_SECONDS = 1.0F;
    private static final double HALF_LIFE_PER_FADE_SECOND = 0.1;
    private static final double LN_2 = Math.log(2.0);

    public interface Scope {
        float[] lookup(String name);
    }

    private final String text;
    private final Node root;
    private final List<IdentifierNode> identifiers;
    private final EvaluationContext context = new EvaluationContext();

    private LumenExpression(String text, Node root, List<IdentifierNode> identifiers) {
        this.text = text;
        this.root = root;
        this.identifiers = identifiers;
    }

    public static LumenExpression parse(String text) {
        Parser parser = new Parser(text);
        Node root = parser.parseExpression();
        return new LumenExpression(text, root, parser.identifiers);
    }

    public float[] evaluate(Scope scope, float frameTimeSeconds) {
        this.evaluateTree(scope, frameTimeSeconds);
        return Arrays.copyOf(this.root.values, this.root.componentCount);
    }

    void evaluateInto(Scope scope, float frameTimeSeconds, float[] target) {
        this.evaluateTree(scope, frameTimeSeconds);
        Node result = this.root;
        if (result.componentCount == 1) {
            Arrays.fill(target, result.values[0]);
            return;
        }
        int copiedCount = Math.min(result.componentCount, target.length);
        System.arraycopy(result.values, 0, target, 0, copiedCount);
        Arrays.fill(target, copiedCount, target.length, 0.0F);
    }

    Set<String> referencedNames() {
        Set<String> names = new LinkedHashSet<>();
        for (IdentifierNode identifier : this.identifiers) {
            names.add(identifier.name);
        }
        return names;
    }

    void linkIdentifiers(Function<String, float[]> liveValueByName) {
        for (IdentifierNode identifier : this.identifiers) {
            identifier.linkedValue = liveValueByName.apply(identifier.name);
        }
    }

    @Override
    public String toString() {
        return this.text;
    }

    private void evaluateTree(Scope scope, float frameTimeSeconds) {
        EvaluationContext context = this.context;
        context.scope = scope;
        if (frameTimeSeconds > 0.0F) {
            context.elapsedSeconds += frameTimeSeconds;
        }
        this.root.evaluate(context);
    }

    private static float asFloat(boolean value) {
        return value ? TRUE : FALSE;
    }

    private static int broadcastWidth(int width, Node node) {
        if (width == node.componentCount || node.componentCount == 1) {
            return width;
        }
        if (width == 1) {
            return node.componentCount;
        }
        throw new IllegalStateException("Mismatched vector sizes " + width + " and " + node.componentCount);
    }

    private static boolean areComponentsEqual(Node left, Node right, float tolerance) {
        int width = broadcastWidth(left.componentCount, right);
        for (int i = 0; i < width; i++) {
            boolean isWithinTolerance = Math.abs(left.componentAt(i) - right.componentAt(i)) <= tolerance;
            if (!isWithinTolerance) {
                return false;
            }
        }
        return true;
    }

    private static final class EvaluationContext {
        Scope scope;
        double elapsedSeconds;
    }

    private abstract static class Node {
        float[] values = new float[MAX_VECTOR_COMPONENTS];
        int componentCount;

        abstract void evaluate(EvaluationContext context);

        final float[] resizeResult(int count) {
            if (this.values.length < count) {
                this.values = new float[count];
            }
            this.componentCount = count;
            return this.values;
        }

        final void setScalar(float value) {
            this.values[0] = value;
            this.componentCount = 1;
        }

        final void setBoolean(boolean value) {
            this.setScalar(asFloat(value));
        }

        final void setVector(float[] source, int count) {
            System.arraycopy(source, 0, this.resizeResult(count), 0, count);
        }

        final boolean isTrue() {
            return this.values[0] != FALSE;
        }

        final float componentAt(int index) {
            return this.componentCount == 1 ? this.values[0] : this.values[index];
        }
    }

    private static final class ConstantNode extends Node {
        ConstantNode(float... constantValues) {
            this.setVector(constantValues, constantValues.length);
        }

        @Override
        void evaluate(EvaluationContext context) {
        }
    }

    private static final class IdentifierNode extends Node {
        final String name;
        float[] linkedValue;

        IdentifierNode(String name) {
            this.name = name;
        }

        @Override
        void evaluate(EvaluationContext context) {
            float[] value = this.linkedValue;
            if (value == null && context.scope != null) {
                value = context.scope.lookup(this.name);
            }
            if (value == null || value.length == 0) {
                throw new IllegalStateException("Unknown identifier '" + this.name + "'");
            }
            this.setVector(value, value.length);
        }
    }

    private static final class SwizzleNode extends Node {
        final Node source;
        final int[] selectedComponents;
        final String suffix;

        SwizzleNode(Node source, int[] selectedComponents, String suffix) {
            this.source = source;
            this.selectedComponents = selectedComponents;
            this.suffix = suffix;
        }

        @Override
        void evaluate(EvaluationContext context) {
            Node source = this.source;
            source.evaluate(context);
            if (source.componentCount == MATRIX_COMPONENTS && Character.isDigit(this.suffix.charAt(0))) {
                float[] column = this.resizeResult(MAX_VECTOR_COMPONENTS);
                System.arraycopy(source.values, this.selectedComponents[0] * MAX_VECTOR_COMPONENTS, column, 0,
                        MAX_VECTOR_COMPONENTS);
                return;
            }
            float[] result = this.resizeResult(this.selectedComponents.length);
            for (int i = 0; i < this.selectedComponents.length; i++) {
                int component = this.selectedComponents[i];
                if (component >= source.componentCount) {
                    throw new IllegalStateException("." + this.suffix + " on a " + source.componentCount
                            + "-component value");
                }
                result[i] = source.values[component];
            }
        }
    }

    private static final class NegateNode extends Node {
        final Node operand;

        NegateNode(Node operand) {
            this.operand = operand;
        }

        @Override
        void evaluate(EvaluationContext context) {
            Node operand = this.operand;
            operand.evaluate(context);
            float[] result = this.resizeResult(operand.componentCount);
            for (int i = 0; i < operand.componentCount; i++) {
                result[i] = -operand.values[i];
            }
        }
    }

    private static final class NotNode extends Node {
        final Node operand;

        NotNode(Node operand) {
            this.operand = operand;
        }

        @Override
        void evaluate(EvaluationContext context) {
            this.operand.evaluate(context);
            this.setBoolean(!this.operand.isTrue());
        }
    }

    private enum Operator {
        ADD("+"),
        SUBTRACT("-"),
        MULTIPLY("*"),
        DIVIDE("/"),
        REMAINDER("%"),
        LESS_THAN("<"),
        LESS_OR_EQUAL("<="),
        GREATER_THAN(">"),
        GREATER_OR_EQUAL(">=");

        final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        float apply(float left, float right) {
            return switch (this) {
                case ADD -> left + right;
                case SUBTRACT -> left - right;
                case MULTIPLY -> left * right;
                case DIVIDE -> left / right;
                case REMAINDER -> left % right;
                case LESS_THAN -> asFloat(left < right);
                case LESS_OR_EQUAL -> asFloat(left <= right);
                case GREATER_THAN -> asFloat(left > right);
                case GREATER_OR_EQUAL -> asFloat(left >= right);
            };
        }
    }

    private static final class BinaryNode extends Node {
        final Operator operator;
        final Node left;
        final Node right;

        BinaryNode(Operator operator, Node left, Node right) {
            this.operator = operator;
            this.left = left;
            this.right = right;
        }

        @Override
        void evaluate(EvaluationContext context) {
            Node left = this.left;
            Node right = this.right;
            left.evaluate(context);
            right.evaluate(context);
            int width = broadcastWidth(left.componentCount, right);
            float[] result = this.resizeResult(width);
            for (int i = 0; i < width; i++) {
                result[i] = this.operator.apply(left.componentAt(i), right.componentAt(i));
            }
        }
    }

    private static final class EqualityNode extends Node {
        final boolean isInequality;
        final Node left;
        final Node right;

        EqualityNode(boolean isInequality, Node left, Node right) {
            this.isInequality = isInequality;
            this.left = left;
            this.right = right;
        }

        @Override
        void evaluate(EvaluationContext context) {
            this.left.evaluate(context);
            this.right.evaluate(context);
            this.setBoolean(areComponentsEqual(this.left, this.right, EXACT_EQUALITY) != this.isInequality);
        }
    }

    private enum LogicalOperator {
        AND(false),
        OR(true);

        final boolean leftValueDecidingResult;

        LogicalOperator(boolean leftValueDecidingResult) {
            this.leftValueDecidingResult = leftValueDecidingResult;
        }
    }

    private static final class LogicalNode extends Node {
        final LogicalOperator operator;
        final Node left;
        final Node right;

        LogicalNode(LogicalOperator operator, Node left, Node right) {
            this.operator = operator;
            this.left = left;
            this.right = right;
        }

        @Override
        void evaluate(EvaluationContext context) {
            this.left.evaluate(context);
            if (this.left.isTrue() == this.operator.leftValueDecidingResult) {
                this.setBoolean(this.operator.leftValueDecidingResult);
                return;
            }
            this.right.evaluate(context);
            this.setBoolean(this.right.isTrue());
        }
    }

    private static final class IfNode extends Node {
        final Node[] conditionsAndBranches;

        IfNode(Node[] conditionsAndBranches) {
            this.conditionsAndBranches = conditionsAndBranches;
        }

        @Override
        void evaluate(EvaluationContext context) {
            Node[] arguments = this.conditionsAndBranches;
            for (int i = 0; i + 1 < arguments.length; i += 2) {
                Node condition = arguments[i];
                condition.evaluate(context);
                if (condition.isTrue()) {
                    this.takeBranch(arguments[i + 1], context);
                    return;
                }
            }
            Node elseBranch = arguments[arguments.length - 1];
            this.takeBranch(elseBranch, context);
        }

        private void takeBranch(Node branch, EvaluationContext context) {
            branch.evaluate(context);
            this.setVector(branch.values, branch.componentCount);
        }
    }

    private static final class SmoothNode extends Node {
        final Node target;
        final Node fadeUpSeconds;
        final Node fadeDownSeconds;
        float[] smoothedValues;
        double lastEvaluationSeconds;

        SmoothNode(Node target, Node fadeUpSeconds, Node fadeDownSeconds) {
            this.target = target;
            this.fadeUpSeconds = fadeUpSeconds;
            this.fadeDownSeconds = fadeDownSeconds;
        }

        @Override
        void evaluate(EvaluationContext context) {
            Node target = this.target;
            target.evaluate(context);
            int width = target.componentCount;
            float fadeUp = evaluateFadeSeconds(this.fadeUpSeconds, DEFAULT_SMOOTH_FADE_SECONDS, context);
            float fadeDown = evaluateFadeSeconds(this.fadeDownSeconds, fadeUp, context);
            boolean isFirstEvaluation = this.smoothedValues == null || this.smoothedValues.length != width;
            if (isFirstEvaluation) {
                this.smoothedValues = Arrays.copyOf(target.values, width);
            } else {
                this.approachTarget(context.elapsedSeconds - this.lastEvaluationSeconds, fadeUp, fadeDown);
            }
            this.lastEvaluationSeconds = context.elapsedSeconds;
            this.setVector(this.smoothedValues, width);
        }

        private static float evaluateFadeSeconds(Node fadeSeconds, float fallback, EvaluationContext context) {
            if (fadeSeconds == null) {
                return fallback;
            }
            fadeSeconds.evaluate(context);
            return fadeSeconds.values[0];
        }

        private void approachTarget(double elapsedSeconds, float fadeUp, float fadeDown) {
            if (elapsedSeconds <= 0.0) {
                return;
            }
            float[] smoothed = this.smoothedValues;
            for (int i = 0; i < smoothed.length; i++) {
                float targetValue = this.target.values[i];
                float fadeSeconds = targetValue > smoothed[i] ? fadeUp : fadeDown;
                if (fadeSeconds > 0.0F) {
                    smoothed[i] += (float) ((targetValue - smoothed[i]) * fadeProgress(elapsedSeconds, fadeSeconds));
                } else {
                    smoothed[i] = targetValue;
                }
            }
        }

        private static double fadeProgress(double elapsedSeconds, float fadeSeconds) {
            double halfLifeSeconds = HALF_LIFE_PER_FADE_SECOND * fadeSeconds;
            return -Math.expm1(-elapsedSeconds * LN_2 / halfLifeSeconds);
        }
    }

    private enum BuiltinFunction {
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
        MIN("min", 2, UNLIMITED_ARGUMENTS),
        MAX("max", 2, UNLIMITED_ARGUMENTS),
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
        IN("in", 2, UNLIMITED_ARGUMENTS),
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
        IF("if", 3, UNLIMITED_ARGUMENTS),
        SMOOTH("smooth", 1, 4);

        private static final Map<String, BuiltinFunction> BY_SCRIPT_NAME = new HashMap<>();

        static {
            for (BuiltinFunction function : values()) {
                BY_SCRIPT_NAME.put(function.scriptName, function);
            }
        }

        final String scriptName;
        final int minimumArguments;
        final int maximumArguments;

        BuiltinFunction(String scriptName, int minimumArguments, int maximumArguments) {
            this.scriptName = scriptName;
            this.minimumArguments = minimumArguments;
            this.maximumArguments = maximumArguments;
        }

        static BuiltinFunction named(String scriptName) {
            return BY_SCRIPT_NAME.get(scriptName);
        }

        boolean acceptsArgumentCount(int count) {
            boolean isInRange = count >= this.minimumArguments && count <= this.maximumArguments;
            boolean needsElseBranch = this == IF && count % 2 == 0;
            return isInRange && !needsElseBranch;
        }
    }

    private static final class CallNode extends Node {
        final BuiltinFunction function;
        final Node[] arguments;

        CallNode(BuiltinFunction function, Node[] arguments) {
            this.function = function;
            this.arguments = arguments;
        }

        @Override
        void evaluate(EvaluationContext context) {
            switch (this.function) {
                case RANDOM -> this.evaluateRandom(context);
                case RANDOM_INT -> this.evaluateRandomInt(context);
                case IN -> this.evaluateIn(context);
                case EQUALS -> this.evaluateEquals(context);
                case BETWEEN -> this.evaluateBetween(context);
                case VEC2, IVEC2, BVEC2 -> this.constructVector(context, 2);
                case VEC3, IVEC3, BVEC3 -> this.constructVector(context, 3);
                case VEC4, IVEC4, BVEC4 -> this.constructVector(context, 4);
                case LENGTH -> this.evaluateLength(context);
                case DOT -> this.evaluateDot(context);
                case DISTANCE -> this.evaluateDistance(context);
                default -> this.evaluateComponentWise(context);
            }
        }

        private int evaluateArgumentsAndBroadcast(EvaluationContext context) {
            int width = 1;
            for (Node argument : this.arguments) {
                argument.evaluate(context);
                width = broadcastWidth(width, argument);
            }
            return width;
        }

        private float firstComponentOf(int argumentIndex) {
            return this.arguments[argumentIndex].values[0];
        }

        private void evaluateRandom(EvaluationContext context) {
            this.evaluateArgumentsAndBroadcast(context);
            float unitRandom = ThreadLocalRandom.current().nextFloat();
            if (this.arguments.length != 2) {
                this.setScalar(unitRandom);
                return;
            }
            float low = this.firstComponentOf(0);
            float high = this.firstComponentOf(1);
            this.setScalar(low + unitRandom * (high - low));
        }

        private void evaluateRandomInt(EvaluationContext context) {
            this.evaluateArgumentsAndBroadcast(context);
            ThreadLocalRandom random = ThreadLocalRandom.current();
            int value = switch (this.arguments.length) {
                case 0 -> random.nextInt();
                case 1 -> random.nextInt(Math.max(1, (int) this.firstComponentOf(0)));
                default -> {
                    int low = (int) this.firstComponentOf(0);
                    int high = (int) this.firstComponentOf(1);
                    yield low + random.nextInt(Math.max(1, high - low));
                }
            };
            this.setScalar(value);
        }

        private void evaluateIn(EvaluationContext context) {
            Node value = this.arguments[0];
            value.evaluate(context);
            for (int i = 1; i < this.arguments.length; i++) {
                Node candidate = this.arguments[i];
                candidate.evaluate(context);
                if (areComponentsEqual(value, candidate, EXACT_EQUALITY)) {
                    this.setBoolean(true);
                    return;
                }
            }
            this.setBoolean(false);
        }

        private void evaluateEquals(EvaluationContext context) {
            this.evaluateArgumentsAndBroadcast(context);
            boolean hasTolerance = this.arguments.length == 3;
            float tolerance = hasTolerance ? this.firstComponentOf(2) : EXACT_EQUALITY;
            this.setBoolean(areComponentsEqual(this.arguments[0], this.arguments[1], tolerance));
        }

        private void evaluateBetween(EvaluationContext context) {
            int width = this.evaluateArgumentsAndBroadcast(context);
            Node value = this.arguments[0];
            Node low = this.arguments[1];
            Node high = this.arguments[2];
            for (int i = 0; i < width; i++) {
                float component = value.componentAt(i);
                boolean isInside = component >= low.componentAt(i) && component <= high.componentAt(i);
                if (!isInside) {
                    this.setBoolean(false);
                    return;
                }
            }
            this.setBoolean(true);
        }

        private void evaluateLength(EvaluationContext context) {
            Node vector = this.arguments[0];
            vector.evaluate(context);
            double sumOfSquares = 0.0;
            for (int i = 0; i < vector.componentCount; i++) {
                float component = vector.values[i];
                sumOfSquares += component * component;
            }
            this.setScalar((float) Math.sqrt(sumOfSquares));
        }

        private void evaluateDot(EvaluationContext context) {
            int width = this.evaluateArgumentsAndBroadcast(context);
            double sum = 0.0;
            for (int i = 0; i < width; i++) {
                sum += this.arguments[0].componentAt(i) * this.arguments[1].componentAt(i);
            }
            this.setScalar((float) sum);
        }

        private void evaluateDistance(EvaluationContext context) {
            int width = this.evaluateArgumentsAndBroadcast(context);
            double sumOfSquares = 0.0;
            for (int i = 0; i < width; i++) {
                float difference = this.arguments[0].componentAt(i) - this.arguments[1].componentAt(i);
                sumOfSquares += difference * difference;
            }
            this.setScalar((float) Math.sqrt(sumOfSquares));
        }

        private void constructVector(EvaluationContext context, int size) {
            for (Node argument : this.arguments) {
                argument.evaluate(context);
            }
            float[] result = this.resizeResult(size);
            boolean isSingleScalar = this.arguments.length == 1 && this.arguments[0].componentCount == 1;
            if (isSingleScalar) {
                Arrays.fill(result, 0, size, this.firstComponentOf(0));
            } else {
                this.concatenateArgumentComponents(result, size);
            }
            for (int i = 0; i < size; i++) {
                result[i] = this.convertVectorElement(result[i]);
            }
        }

        private void concatenateArgumentComponents(float[] result, int size) {
            int filled = 0;
            for (Node argument : this.arguments) {
                for (int i = 0; i < argument.componentCount && filled < size; i++) {
                    result[filled++] = argument.values[i];
                }
            }
            if (filled < size) {
                throw new IllegalStateException(this.function.scriptName + "() needs " + size + " components, got "
                        + filled);
            }
        }

        private float convertVectorElement(float element) {
            return switch (this.function) {
                case IVEC2, IVEC3, IVEC4 -> (int) element;
                case BVEC2, BVEC3, BVEC4 -> asFloat(element != FALSE);
                default -> element;
            };
        }

        private void evaluateComponentWise(EvaluationContext context) {
            int width = this.evaluateArgumentsAndBroadcast(context);
            float[] result = this.resizeResult(width);
            for (int i = 0; i < width; i++) {
                result[i] = this.computeComponent(i, this.arguments[0].componentAt(i));
            }
        }

        private float argumentComponent(int argumentIndex, int component) {
            return this.arguments[argumentIndex].componentAt(component);
        }

        private float computeComponent(int component, float first) {
            return switch (this.function) {
                case SIN, COS, ASIN, ACOS, TAN, ATAN, ATAN2, TORAD, RADIANS, TODEG, DEGREES ->
                        this.computeAngleFunction(component, first);
                case EXP, EXP2, EXP10, LOG, LOG2, LOG10, SQRT, POW -> this.computeExponentFunction(component, first);
                case MIN, MAX -> this.computeExtreme(component, first);
                case CLAMP -> Math.min(Math.max(first, this.argumentComponent(1, component)),
                        this.argumentComponent(2, component));
                case MIX -> first + (this.argumentComponent(1, component) - first)
                        * this.argumentComponent(2, component);
                case STEP, EDGE -> this.argumentComponent(1, component) < first ? 0.0F : 1.0F;
                case SMOOTHSTEP -> this.computeSmoothstep(component, first);
                default -> this.computeRoundingFunction(component, first);
            };
        }

        private float computeAngleFunction(int component, float angle) {
            return switch (this.function) {
                case SIN -> (float) Math.sin(angle);
                case COS -> (float) Math.cos(angle);
                case ASIN -> (float) Math.asin(angle);
                case ACOS -> (float) Math.acos(angle);
                case TAN -> (float) Math.tan(angle);
                case ATAN -> (float) (this.arguments.length == 2
                        ? Math.atan2(angle, this.argumentComponent(1, component)) : Math.atan(angle));
                case ATAN2 -> (float) Math.atan2(angle, this.argumentComponent(1, component));
                case TORAD, RADIANS -> (float) Math.toRadians(angle);
                case TODEG, DEGREES -> (float) Math.toDegrees(angle);
                default -> throw this.notComponentWise();
            };
        }

        private float computeExponentFunction(int component, float first) {
            return switch (this.function) {
                case EXP -> (float) Math.exp(first);
                case EXP2 -> (float) Math.pow(2.0, first);
                case EXP10 -> (float) Math.pow(10.0, first);
                case LOG -> this.computeLogarithm(component, first);
                case LOG2 -> (float) (Math.log(first) / LN_2);
                case LOG10 -> (float) Math.log10(first);
                case SQRT -> (float) Math.sqrt(first);
                case POW -> (float) Math.pow(first, this.argumentComponent(1, component));
                default -> throw this.notComponentWise();
            };
        }

        private float computeLogarithm(int component, float first) {
            boolean hasExplicitBase = this.arguments.length == 2;
            if (!hasExplicitBase) {
                return (float) Math.log(first);
            }
            float base = first;
            float value = this.argumentComponent(1, component);
            return (float) (Math.log(value) / Math.log(base));
        }

        private float computeExtreme(int component, float first) {
            float extreme = first;
            for (int argumentIndex = 1; argumentIndex < this.arguments.length; argumentIndex++) {
                float candidate = this.argumentComponent(argumentIndex, component);
                extreme = this.function == BuiltinFunction.MIN ? Math.min(extreme, candidate)
                        : Math.max(extreme, candidate);
            }
            return extreme;
        }

        private float computeSmoothstep(int component, float first) {
            float progress = (this.argumentComponent(2, component) - first)
                    / (this.argumentComponent(1, component) - first);
            return hermite(Math.min(Math.max(progress, 0.0F), 1.0F));
        }

        private static float hermite(float progress) {
            return progress * progress * (3.0F - 2.0F * progress);
        }

        private float computeRoundingFunction(int component, float first) {
            return switch (this.function) {
                case ABS -> Math.abs(first);
                case FLOOR -> (float) Math.floor(first);
                case CEIL -> (float) Math.ceil(first);
                case ROUND -> Math.round(first);
                case SIGNUM, SIGN -> Math.signum(first);
                case TO_INT -> (int) first;
                case TO_FLOAT -> first;
                case FRAC -> (float) (first - Math.floor(first));
                case FMOD -> this.computeFlooredModulo(first, this.argumentComponent(1, component));
                default -> throw this.notComponentWise();
            };
        }

        private float computeFlooredModulo(float dividend, float divisor) {
            return (float) (dividend - divisor * Math.floor(dividend / divisor));
        }

        private IllegalStateException notComponentWise() {
            return new IllegalStateException("Not a component-wise function: " + this.function.scriptName);
        }
    }

    private enum OperatorFunction {
        NEGATE("negate", 1),
        NOT("not", 1),
        ADD("add", 2),
        SUBTRACT("subtract", 2),
        MULTIPLY("multiply", 2),
        DIVIDE("divide", 2),
        REMAINDER("remainder", 2),
        NOT_EQUALS("notEquals", 2),
        LESS_THAN("lessThan", 2),
        LESS_THAN_OR_EQUALS("lessThanOrEquals", 2),
        MORE_THAN("moreThan", 2),
        MORE_THAN_OR_EQUALS("moreThanOrEquals", 2),
        AND("and", 2),
        OR("or", 2);

        final String scriptName;
        final int arity;

        OperatorFunction(String scriptName, int arity) {
            this.scriptName = scriptName;
            this.arity = arity;
        }

        static OperatorFunction named(String scriptName) {
            for (OperatorFunction function : values()) {
                if (function.scriptName.equals(scriptName)) {
                    return function;
                }
            }
            return null;
        }

        Node build(Node first, Node second) {
            return switch (this) {
                case NEGATE -> new NegateNode(first);
                case NOT -> new NotNode(first);
                case ADD -> new BinaryNode(Operator.ADD, first, second);
                case SUBTRACT -> new BinaryNode(Operator.SUBTRACT, first, second);
                case MULTIPLY -> new BinaryNode(Operator.MULTIPLY, first, second);
                case DIVIDE -> new BinaryNode(Operator.DIVIDE, first, second);
                case REMAINDER -> new BinaryNode(Operator.REMAINDER, first, second);
                case NOT_EQUALS -> new EqualityNode(true, first, second);
                case LESS_THAN -> new BinaryNode(Operator.LESS_THAN, first, second);
                case LESS_THAN_OR_EQUALS -> new BinaryNode(Operator.LESS_OR_EQUAL, first, second);
                case MORE_THAN -> new BinaryNode(Operator.GREATER_THAN, first, second);
                case MORE_THAN_OR_EQUALS -> new BinaryNode(Operator.GREATER_OR_EQUAL, first, second);
                case AND -> new LogicalNode(LogicalOperator.AND, first, second);
                case OR -> new LogicalNode(LogicalOperator.OR, first, second);
            };
        }
    }

    private static final class Parser {
        private static final char END_OF_INPUT = '\0';
        private static final Operator[] COMPARISON_OPERATORS = {
                Operator.LESS_OR_EQUAL, Operator.GREATER_OR_EQUAL, Operator.LESS_THAN, Operator.GREATER_THAN};
        private static final Operator[] ADDITIVE_OPERATORS = {Operator.ADD, Operator.SUBTRACT};
        private static final Operator[] MULTIPLICATIVE_OPERATORS = {
                Operator.MULTIPLY, Operator.DIVIDE, Operator.REMAINDER};
        private static final String[] COMPONENT_NAME_SETS = {"xyzw", "rgba", "stpq"};

        final String text;
        final List<IdentifierNode> identifiers = new ArrayList<>();
        int position;

        Parser(String text) {
            this.text = text;
        }

        Node parseExpression() {
            Node expression = this.parseLogicalOr();
            this.skipWhitespace();
            if (this.position < this.text.length()) {
                throw this.errorHere("Unexpected '" + this.text.charAt(this.position) + "'");
            }
            return expression;
        }

        private Node parseLogicalOr() {
            Node left = this.parseLogicalAnd();
            while (this.consumeIfPresent("||")) {
                left = new LogicalNode(LogicalOperator.OR, left, this.parseLogicalAnd());
            }
            return left;
        }

        private Node parseLogicalAnd() {
            Node left = this.parseEquality();
            while (this.consumeIfPresent("&&")) {
                left = new LogicalNode(LogicalOperator.AND, left, this.parseEquality());
            }
            return left;
        }

        private Node parseEquality() {
            Node left = this.parseComparison();
            while (true) {
                if (this.consumeIfPresent("==")) {
                    left = new EqualityNode(false, left, this.parseComparison());
                } else if (this.consumeIfPresent("!=")) {
                    left = new EqualityNode(true, left, this.parseComparison());
                } else {
                    return left;
                }
            }
        }

        private Node parseComparison() {
            return this.parseLeftAssociative(COMPARISON_OPERATORS, this::parseAdditive);
        }

        private Node parseAdditive() {
            return this.parseLeftAssociative(ADDITIVE_OPERATORS, this::parseMultiplicative);
        }

        private Node parseMultiplicative() {
            return this.parseLeftAssociative(MULTIPLICATIVE_OPERATORS, this::parseUnary);
        }

        private Node parseLeftAssociative(Operator[] operators, Supplier<Node> parseOperand) {
            Node left = parseOperand.get();
            while (true) {
                Operator operator = this.consumeOperator(operators);
                if (operator == null) {
                    return left;
                }
                left = new BinaryNode(operator, left, parseOperand.get());
            }
        }

        private Node parseUnary() {
            if (this.consumeIfPresent("-")) {
                return negate(this.parseUnary());
            }
            if (this.consumeIfPresent("+")) {
                return this.parseUnary();
            }
            boolean isLogicalNot = this.peekCharacter() == '!' && !this.text.startsWith("!=", this.position);
            if (isLogicalNot) {
                this.position++;
                return new NotNode(this.parseUnary());
            }
            return this.parseComponentSelections();
        }

        private static Node negate(Node operand) {
            if (operand instanceof ConstantNode constant && constant.componentCount == 1) {
                return new ConstantNode(-constant.values[0]);
            }
            return new NegateNode(operand);
        }

        private Node parseComponentSelections() {
            Node node = this.parsePrimary();
            while (this.peekCharacter() == '.') {
                this.position++;
                int suffixStart = this.position;
                boolean isNumericIndex = this.hasDigitAt(this.position);
                String suffix = this.readWhile(isNumericIndex ? Character::isDigit : Character::isLetter);
                int[] components = isNumericIndex ? this.parseComponentIndex(suffix, suffixStart)
                        : this.parseComponentLetters(suffix, suffixStart);
                node = new SwizzleNode(node, components, suffix);
            }
            return node;
        }

        private int[] parseComponentIndex(String suffix, int suffixStart) {
            if (suffix.length() != 1 || suffix.charAt(0) - '0' >= MAX_VECTOR_COMPONENTS) {
                throw this.errorAt(suffixStart, "Invalid component index '." + suffix + "'");
            }
            return new int[] {suffix.charAt(0) - '0'};
        }

        private int[] parseComponentLetters(String suffix, int suffixStart) {
            if (suffix.isEmpty() || suffix.length() > MAX_VECTOR_COMPONENTS) {
                throw this.errorAt(suffixStart, "Invalid component selection '." + suffix + "'");
            }
            String componentNames = componentNameSetStartingWith(suffix.charAt(0));
            int[] components = new int[suffix.length()];
            for (int i = 0; i < components.length; i++) {
                components[i] = componentNames == null ? -1 : componentNames.indexOf(suffix.charAt(i));
                if (components[i] < 0) {
                    throw this.errorAt(suffixStart, "Invalid component selection '." + suffix + "'");
                }
            }
            return components;
        }

        private static String componentNameSetStartingWith(char firstLetter) {
            for (String componentNames : COMPONENT_NAME_SETS) {
                if (componentNames.indexOf(firstLetter) >= 0) {
                    return componentNames;
                }
            }
            return null;
        }

        private Node parsePrimary() {
            char next = this.peekCharacter();
            if (next == END_OF_INPUT) {
                throw this.errorHere("Unexpected end of expression");
            }
            if (next == '(') {
                return this.parseParenthesized();
            }
            if (this.isNumberStart(next)) {
                return this.parseNumber();
            }
            if (Character.isLetter(next) || next == '_') {
                return this.parseNameOrCall();
            }
            throw this.errorHere("Unexpected '" + next + "'");
        }

        private Node parseParenthesized() {
            this.position++;
            Node inner = this.parseLogicalOr();
            this.expectCharacter(')');
            return inner;
        }

        private boolean isNumberStart(char next) {
            return Character.isDigit(next) || next == '.' && this.hasDigitAt(this.position + 1);
        }

        private Node parseNameOrCall() {
            int nameStart = this.position;
            String name = this.readWhile(Parser::isIdentifierPart);
            if (this.peekCharacter() == '(') {
                this.position++;
                return this.parseCall(name, nameStart);
            }
            return this.namedValue(name);
        }

        private Node namedValue(String name) {
            return switch (name) {
                case "pi" -> new ConstantNode((float) Math.PI);
                case "true" -> new ConstantNode(TRUE);
                case "false" -> new ConstantNode(FALSE);
                default -> {
                    IdentifierNode identifier = new IdentifierNode(name);
                    this.identifiers.add(identifier);
                    yield identifier;
                }
            };
        }

        private Node parseCall(String name, int nameStart) {
            BuiltinFunction builtin = BuiltinFunction.named(name);
            OperatorFunction operatorFunction = OperatorFunction.named(name);
            if (builtin == null && operatorFunction == null) {
                throw this.errorAt(nameStart, "Unknown function '" + name + "'");
            }
            List<Node> arguments = this.parseArgumentList();
            if (builtin != null) {
                return this.buildBuiltinCall(builtin, arguments, nameStart);
            }
            if (arguments.size() != operatorFunction.arity) {
                throw this.wrongArgumentCount(arguments.size(), name, nameStart);
            }
            Node second = arguments.size() > 1 ? arguments.get(1) : null;
            return operatorFunction.build(arguments.get(0), second);
        }

        private List<Node> parseArgumentList() {
            List<Node> arguments = new ArrayList<>();
            if (this.peekCharacter() != ')') {
                do {
                    arguments.add(this.parseLogicalOr());
                } while (this.consumeIfPresent(","));
            }
            this.expectCharacter(')');
            return arguments;
        }

        private Node buildBuiltinCall(BuiltinFunction function, List<Node> arguments, int nameStart) {
            if (!function.acceptsArgumentCount(arguments.size())) {
                throw this.wrongArgumentCount(arguments.size(), function.scriptName, nameStart);
            }
            return switch (function) {
                case IF -> new IfNode(arguments.toArray(new Node[0]));
                case SMOOTH -> buildSmooth(arguments);
                default -> new CallNode(function, arguments.toArray(new Node[0]));
            };
        }

        private static Node buildSmooth(List<Node> arguments) {
            int count = arguments.size();
            boolean hasCallSiteId = count == 4 || count > 1 && arguments.get(0) instanceof ConstantNode;
            int targetIndex = hasCallSiteId ? 1 : 0;
            return new SmoothNode(arguments.get(targetIndex), argumentOrNull(arguments, targetIndex + 1),
                    argumentOrNull(arguments, targetIndex + 2));
        }

        private static Node argumentOrNull(List<Node> arguments, int index) {
            return index < arguments.size() ? arguments.get(index) : null;
        }

        private Node parseNumber() {
            int numberStart = this.position;
            this.skipDigits();
            if (this.hasCharacterAt(this.position, '.')) {
                this.position++;
                this.skipDigits();
            }
            this.skipExponent();
            int numberEnd = this.position;
            if (this.hasCharacterAt(this.position, 'f') || this.hasCharacterAt(this.position, 'F')) {
                this.position++;
            }
            if (this.position < this.text.length() && isIdentifierPart(this.text.charAt(this.position))) {
                throw this.errorAt(numberStart, "Malformed number");
            }
            return new ConstantNode(Float.parseFloat(this.text.substring(numberStart, numberEnd)));
        }

        private void skipExponent() {
            if (!this.hasCharacterAt(this.position, 'e') && !this.hasCharacterAt(this.position, 'E')) {
                return;
            }
            int exponentDigitsStart = this.position + 1;
            if (this.hasCharacterAt(exponentDigitsStart, '+') || this.hasCharacterAt(exponentDigitsStart, '-')) {
                exponentDigitsStart++;
            }
            if (this.hasDigitAt(exponentDigitsStart)) {
                this.position = exponentDigitsStart;
                this.skipDigits();
            }
        }

        private void skipDigits() {
            this.readWhile(Character::isDigit);
        }

        private String readWhile(IntPredicate isPartOfToken) {
            int start = this.position;
            while (this.position < this.text.length() && isPartOfToken.test(this.text.charAt(this.position))) {
                this.position++;
            }
            return this.text.substring(start, this.position);
        }

        private static boolean isIdentifierPart(int character) {
            return Character.isLetterOrDigit(character) || character == '_';
        }

        private boolean hasCharacterAt(int index, char expected) {
            return index < this.text.length() && this.text.charAt(index) == expected;
        }

        private boolean hasDigitAt(int index) {
            return index < this.text.length() && Character.isDigit(this.text.charAt(index));
        }

        private void skipWhitespace() {
            this.readWhile(Character::isWhitespace);
        }

        private char peekCharacter() {
            this.skipWhitespace();
            return this.position < this.text.length() ? this.text.charAt(this.position) : END_OF_INPUT;
        }

        private boolean consumeIfPresent(String token) {
            this.skipWhitespace();
            if (this.text.startsWith(token, this.position)) {
                this.position += token.length();
                return true;
            }
            return false;
        }

        private Operator consumeOperator(Operator[] candidates) {
            for (Operator candidate : candidates) {
                if (this.consumeIfPresent(candidate.symbol)) {
                    return candidate;
                }
            }
            return null;
        }

        private void expectCharacter(char expected) {
            if (this.peekCharacter() != expected) {
                throw this.errorHere("Expected '" + expected + "'");
            }
            this.position++;
        }

        private IllegalArgumentException wrongArgumentCount(int count, String name, int nameStart) {
            return this.errorAt(nameStart, "Wrong argument count " + count + " for " + name + "()");
        }

        private IllegalArgumentException errorHere(String message) {
            return this.errorAt(this.position, message);
        }

        private IllegalArgumentException errorAt(int index, String message) {
            return new IllegalArgumentException(message + " at position " + index + " in \"" + this.text + "\"");
        }
    }
}

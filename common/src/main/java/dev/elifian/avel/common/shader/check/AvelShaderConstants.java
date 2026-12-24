package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Conditional;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Index;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Swizzle;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Folds typed constant expressions with GLSL arithmetic: 32-bit wrapping integers, 32-bit floats. A folded value is a
 * {@link Literal} for a scalar, a {@link Construct} of literals for a vector, and a {@link Construct} of folded elements
 * for an array. Matrices and structs are not folded.
 */
public final class AvelShaderConstants {
    /** Supplies the folded values of named constants, null for names that are not constant. */
    public interface Lookup {
        Expression global(SymbolId id);

        Expression local(Local local);
    }

    private static final String SWIZZLE = "xyzw";

    private AvelShaderConstants() {
    }

    /** Returns the folded value of {@code expression}, or null when it is not a constant expression. */
    public static Expression fold(Expression expression, Lookup lookup) {
        if (expression instanceof Literal) return expression;
        if (expression instanceof GlobalRef global) return lookup.global(global.id());
        if (expression instanceof LocalRef local) return lookup.local(local.local());
        if (expression instanceof Convert convert) return foldConvert(convert, lookup);
        if (expression instanceof Construct construct) return foldConstruct(construct, lookup);
        if (expression instanceof Unary unary) return foldUnary(unary, lookup);
        if (expression instanceof Binary binary) return foldBinary(binary, lookup);
        if (expression instanceof Swizzle swizzle) return foldSwizzle(swizzle, lookup);
        if (expression instanceof Index index) return foldIndex(index, lookup);
        if (expression instanceof Conditional conditional) {
            Expression condition = fold(conditional.condition(), lookup);
            if (!(condition instanceof Literal literal)) return null;
            return fold(literal.booleanValue() ? conditional.whenTrue() : conditional.whenFalse(), lookup);
        }
        return null;
    }

    /** Returns the components of a folded numeric value, or null for a folded array. */
    public static double[] components(Expression folded) {
        if (folded instanceof Literal literal) return new double[] {literal.value()};
        if (!(folded instanceof Construct construct) || !(construct.type() instanceof Numeric)) return null;
        double[] values = new double[construct.arguments().size()];
        for (int i = 0; i < values.length; i++) values[i] = ((Literal) construct.arguments().get(i)).value();
        return values;
    }

    /** Builds the folded form of a numeric value from components already normalized to the scalar of {@code type}. */
    public static Expression value(Numeric type, double[] values, AvelShaderLocation location) {
        Numeric scalar = Numeric.scalar(type.scalar());
        if (type.isScalar()) return new Literal(scalar, values[0], location);
        List<Expression> arguments = new ArrayList<>();
        for (double value : values) arguments.add(new Literal(scalar, value, location));
        return new Construct(type, arguments, location);
    }

    /** Wraps {@code value} into the range and precision of {@code scalar}, as a value of that type would hold it. */
    public static double normalize(Scalar scalar, double value) {
        return switch (scalar) {
            case BOOL -> value != 0 ? 1 : 0;
            case INT -> (int) (long) value;
            case UINT -> (long) value & 0xffffffffL;
            case FLOAT -> (float) value;
        };
    }

    private static Expression foldConvert(Convert convert, Lookup lookup) {
        if (!(convert.type() instanceof Numeric target)) return null;
        double[] values = numeric(convert.value(), lookup);
        if (values == null || target.isMatrix()) return null;
        double[] converted = new double[values.length];
        for (int i = 0; i < values.length; i++) converted[i] = convertComponent(values[i], target.scalar());
        return value(target, converted, convert.location());
    }

    private static double convertComponent(double value, Scalar target) {
        if (target == Scalar.INT || target == Scalar.UINT) return normalize(target, (double) (long) value);
        return normalize(target, value);
    }

    private static Expression foldConstruct(Construct construct, Lookup lookup) {
        if (construct.type() instanceof AvelShaderType.Array) {
            List<Expression> elements = new ArrayList<>();
            for (Expression argument : construct.arguments()) {
                Expression element = fold(argument, lookup);
                if (element == null) return null;
                elements.add(element);
            }
            return new Construct(construct.type(), elements, construct.location());
        }
        if (!(construct.type() instanceof Numeric target) || target.isMatrix()) return null;
        List<Double> gathered = new ArrayList<>();
        for (Expression argument : construct.arguments()) {
            if (argument.type() instanceof Numeric numeric && numeric.isMatrix()) return null;
            double[] values = numeric(argument, lookup);
            if (values == null) return null;
            for (double value : values) gathered.add(value);
        }
        int count = target.componentCount();
        double[] values = new double[count];
        boolean isSplat = gathered.size() == 1;
        for (int i = 0; i < count; i++) values[i] = convertComponent(gathered.get(isSplat ? 0 : i), target.scalar());
        return value(target, values, construct.location());
    }

    private static Expression foldUnary(Unary unary, Lookup lookup) {
        if (!(unary.type() instanceof Numeric type)) return null;
        double[] values = numeric(unary.operand(), lookup);
        if (values == null || type.isMatrix()) return null;
        double[] result = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            switch (unary.operator()) {
                case NEGATE -> result[i] = normalize(type.scalar(), -values[i]);
                case NOT -> result[i] = values[i] != 0 ? 0 : 1;
                case BIT_NOT -> result[i] = normalize(type.scalar(), ~(long) values[i]);
                default -> {
                    return null;
                }
            }
        }
        return value(type, result, unary.location());
    }

    private static Expression foldBinary(Binary binary, Lookup lookup) {
        if (!(binary.type() instanceof Numeric type) || type.isMatrix()) return null;
        if (binary.left().type() instanceof Numeric left && left.isMatrix()) return null;
        if (binary.right().type() instanceof Numeric right && right.isMatrix()) return null;
        double[] left = numeric(binary.left(), lookup);
        if (left == null) return null;
        switch (binary.operator()) {
            case AND -> {
                if (left[0] == 0) return value(type, new double[] {0}, binary.location());
                return fold(binary.right(), lookup);
            }
            case OR -> {
                if (left[0] != 0) return value(type, new double[] {1}, binary.location());
                return fold(binary.right(), lookup);
            }
            case SEQUENCE -> {
                return fold(binary.right(), lookup);
            }
            default -> {
            }
        }
        double[] right = numeric(binary.right(), lookup);
        if (right == null) return null;
        Scalar operandScalar = ((Numeric) binary.left().type()).scalar();
        switch (binary.operator()) {
            case EQUAL, NOT_EQUAL -> {
                boolean isEqual = Arrays.equals(left, right);
                return value(type, new double[] {isEqual == (binary.operator() == BinaryOperator.EQUAL) ? 1 : 0}, binary.location());
            }
            case LESS -> {
                return value(type, new double[] {left[0] < right[0] ? 1 : 0}, binary.location());
            }
            case LESS_EQUAL -> {
                return value(type, new double[] {left[0] <= right[0] ? 1 : 0}, binary.location());
            }
            case GREATER -> {
                return value(type, new double[] {left[0] > right[0] ? 1 : 0}, binary.location());
            }
            case GREATER_EQUAL -> {
                return value(type, new double[] {left[0] >= right[0] ? 1 : 0}, binary.location());
            }
            case XOR -> {
                return value(type, new double[] {(left[0] != 0) != (right[0] != 0) ? 1 : 0}, binary.location());
            }
            default -> {
            }
        }
        int count = type.componentCount();
        double[] result = new double[count];
        for (int i = 0; i < count; i++) {
            double a = left[left.length == 1 ? 0 : i];
            double b = right[right.length == 1 ? 0 : i];
            Double component = arithmetic(binary, operandScalar, type.scalar(), a, b);
            if (component == null) return null;
            result[i] = component;
        }
        return value(type, result, binary.location());
    }

    private static Double arithmetic(Binary binary, Scalar operand, Scalar result, double a, double b) {
        boolean isInteger = operand == Scalar.INT || operand == Scalar.UINT;
        long x = (long) a;
        long y = (long) b;
        double value;
        switch (binary.operator()) {
            case ADD -> value = a + b;
            case SUBTRACT -> value = a - b;
            case MULTIPLY -> value = isInteger ? (double) (x * y) : a * b;
            case DIVIDE -> {
                if (isInteger && y == 0) return null;
                value = isInteger ? (double) (x / y) : a / b;
            }
            case MODULO -> {
                if (y == 0) return null;
                value = x % y;
            }
            case SHIFT_LEFT -> value = x << (y & 31);
            case SHIFT_RIGHT -> value = operand == Scalar.UINT ? (double) (x >>> (y & 31)) : (double) ((int) x >> (y & 31));
            case BIT_AND -> value = x & y;
            case BIT_OR -> value = x | y;
            case BIT_XOR -> value = x ^ y;
            default -> {
                return null;
            }
        }
        return normalize(result, value);
    }

    private static Expression foldSwizzle(Swizzle swizzle, Lookup lookup) {
        double[] values = numeric(swizzle.base(), lookup);
        if (values == null) return null;
        double[] result = new double[swizzle.components().length()];
        for (int i = 0; i < result.length; i++) result[i] = values[SWIZZLE.indexOf(swizzle.components().charAt(i))];
        return value((Numeric) swizzle.type(), result, swizzle.location());
    }

    private static Expression foldIndex(Index index, Lookup lookup) {
        Expression base = fold(index.base(), lookup);
        double[] position = numeric(index.index(), lookup);
        if (base == null || position == null) return null;
        int at = (int) position[0];
        if (base.type() instanceof AvelShaderType.Array) {
            List<Expression> elements = ((Construct) base).arguments();
            return at >= 0 && at < elements.size() ? elements.get(at) : null;
        }
        double[] values = components(base);
        if (values == null || !(index.type() instanceof Numeric type) || !type.isScalar() || at < 0 || at >= values.length) return null;
        return value(type, new double[] {values[at]}, index.location());
    }

    private static double[] numeric(Expression expression, Lookup lookup) {
        Expression folded = fold(expression, lookup);
        return folded == null ? null : components(folded);
    }
}

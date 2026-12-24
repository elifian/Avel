package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;

/**
 * Evaluates operations on scalar literals with GLSL semantics: 32-bit wrapping {@code int} and {@code uint}, single
 * precision {@code float}. Each method returns null where GLSL leaves the result undefined or the result is not a finite
 * literal (division by zero, negative modulo, shifts of 32 or more, a negative float to {@code uint}), so the operation
 * stays in the text and the driver decides.
 */
final class AvelShaderFolding {
    private static final long UINT_MASK = 0xFFFFFFFFL;

    private AvelShaderFolding() {
    }

    static Literal unary(UnaryOperator operator, Literal operand, AvelShaderLocation location) {
        Numeric type = operand.type();
        switch (operator) {
            case NEGATE:
                if (type.scalar() == Scalar.FLOAT) return floating(-(float) operand.value(), location);
                return integer(type.scalar(), -operand.integerValue(), location);
            case NOT:
                return bool(!operand.booleanValue(), location);
            case BIT_NOT:
                return integer(type.scalar(), ~operand.integerValue(), location);
            default:
                return null;
        }
    }

    /** Folds an operation of two scalar literals of one scalar type; {@code resultType} is the IR type of the operation. */
    static Literal binary(BinaryOperator operator, Literal left, Literal right, AvelShaderType resultType, AvelShaderLocation location) {
        if (!left.type().isScalar() || !right.type().isScalar() || !(resultType instanceof Numeric result) || !result.isScalar()) return null;
        Scalar scalar = left.type().scalar();
        switch (operator) {
            case LESS:
                return bool(left.value() < right.value(), location);
            case LESS_EQUAL:
                return bool(left.value() <= right.value(), location);
            case GREATER:
                return bool(left.value() > right.value(), location);
            case GREATER_EQUAL:
                return bool(left.value() >= right.value(), location);
            case EQUAL:
                return bool(left.value() == right.value(), location);
            case NOT_EQUAL:
                return bool(left.value() != right.value(), location);
            case AND:
                return bool(left.booleanValue() && right.booleanValue(), location);
            case OR:
                return bool(left.booleanValue() || right.booleanValue(), location);
            case XOR:
                return bool(left.booleanValue() != right.booleanValue(), location);
            default:
                break;
        }
        if (scalar == Scalar.FLOAT) return floatArithmetic(operator, (float) left.value(), (float) right.value(), location);
        if (scalar == Scalar.BOOL) return null;
        return integerArithmetic(operator, scalar, left.integerValue(), right.integerValue(), location);
    }

    /** Converts a scalar literal to another scalar type, as GLSL constructors do. */
    static Literal convert(Numeric target, Literal value, AvelShaderLocation location) {
        if (!target.isScalar() || !value.type().isScalar()) return null;
        Scalar from = value.type().scalar();
        switch (target.scalar()) {
            case BOOL:
                return bool(value.value() != 0.0, location);
            case FLOAT:
                return floating((float) value.value(), location);
            case INT:
                if (from == Scalar.FLOAT) return integer(Scalar.INT, (long) (float) value.value(), location);
                return integer(Scalar.INT, value.integerValue(), location);
            case UINT:
                if (from == Scalar.FLOAT && value.value() < 0.0) return null;
                if (from == Scalar.FLOAT) return integer(Scalar.UINT, (long) (float) value.value(), location);
                return integer(Scalar.UINT, value.integerValue(), location);
            default:
                throw new IllegalStateException("Unknown scalar " + target.scalar());
        }
    }

    private static Literal floatArithmetic(BinaryOperator operator, float left, float right, AvelShaderLocation location) {
        float value;
        switch (operator) {
            case MULTIPLY:
                value = left * right;
                break;
            case DIVIDE:
                value = left / right;
                break;
            case ADD:
                value = left + right;
                break;
            case SUBTRACT:
                value = left - right;
                break;
            default:
                return null;
        }
        if (!Float.isFinite(value)) return null;
        return floating(value, location);
    }

    private static Literal integerArithmetic(BinaryOperator operator, Scalar scalar, long left, long right, AvelShaderLocation location) {
        switch (operator) {
            case MULTIPLY:
                return integer(scalar, left * right, location);
            case DIVIDE:
                if (right == 0) return null;
                return integer(scalar, left / right, location);
            case MODULO:
                if (right <= 0 || left < 0) return null;
                return integer(scalar, left % right, location);
            case ADD:
                return integer(scalar, left + right, location);
            case SUBTRACT:
                return integer(scalar, left - right, location);
            case SHIFT_LEFT:
                if (right < 0 || right > 31) return null;
                return integer(scalar, left << right, location);
            case SHIFT_RIGHT:
                if (right < 0 || right > 31) return null;
                return integer(scalar, left >> right, location);
            case BIT_AND:
                return integer(scalar, left & right, location);
            case BIT_XOR:
                return integer(scalar, left ^ right, location);
            case BIT_OR:
                return integer(scalar, left | right, location);
            default:
                return null;
        }
    }

    /* uint literals hold 0 to 2^32-1 and int literals the signed range, so wrapping masks to 32 bits and reads it back as each type does. */
    private static Literal integer(Scalar scalar, long value, AvelShaderLocation location) {
        if (scalar == Scalar.UINT) return new Literal(AvelShaderType.UINT, value & UINT_MASK, location);
        return new Literal(AvelShaderType.INT, (int) value, location);
    }

    private static Literal floating(float value, AvelShaderLocation location) {
        return new Literal(AvelShaderType.FLOAT, value, location);
    }

    private static Literal bool(boolean value, AvelShaderLocation location) {
        return new Literal(AvelShaderType.BOOL, value ? 1.0 : 0.0, location);
    }
}

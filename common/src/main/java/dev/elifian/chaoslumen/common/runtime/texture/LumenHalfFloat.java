package dev.elifian.chaoslumen.common.runtime.texture;

final class LumenHalfFloat {
    private static final int MANTISSA_BITS = 10;
    private static final int MANTISSA_MASK = (1 << MANTISSA_BITS) - 1;
    private static final int EXPONENT_MASK = 0x1F;
    private static final int INFINITY_OR_NAN_EXPONENT = 0x1F;
    private static final int SIGN_BIT = 0x8000;
    private static final int MAGNITUDE_MASK = 0x7FFF;
    private static final int EXPONENT_BIAS = 15;
    private static final int MIN_NORMAL_EXPONENT = -14;
    private static final int POSITIVE_INFINITY_BITS = 0x7C00;
    private static final int QUIET_NAN_BITS = 0x7E00;
    private static final float FIRST_VALUE_ROUNDING_TO_INFINITY = 65520.0f;
    private static final float SMALLEST_SUBNORMAL = 0x1p-24f;
    private static final float SUBNORMAL_STEPS_PER_UNIT = 0x1p24f;

    private static final int FLOAT_MANTISSA_BITS = 23;
    private static final int FLOAT_MANTISSA_MASK = (1 << FLOAT_MANTISSA_BITS) - 1;
    private static final int FLOAT_EXPONENT_MASK = 0xFF;
    private static final int FLOAT_EXPONENT_BIAS = 127;
    private static final int FLOAT_SIGN_TO_HALF_SIGN_SHIFT = Integer.SIZE - Short.SIZE;
    private static final int DROPPED_MANTISSA_BITS = FLOAT_MANTISSA_BITS - MANTISSA_BITS;
    private static final int DROPPED_MANTISSA_MASK = (1 << DROPPED_MANTISSA_BITS) - 1;
    private static final int DROPPED_MANTISSA_HALFWAY = 1 << (DROPPED_MANTISSA_BITS - 1);

    private static final int ELEVEN_BIT_FLOAT_MANTISSA_BITS = 6;
    private static final int TEN_BIT_FLOAT_MANTISSA_BITS = 5;

    private LumenHalfFloat() {
    }

    static float toFloat(int halfBits) {
        int exponent = (halfBits >>> MANTISSA_BITS) & EXPONENT_MASK;
        int mantissa = halfBits & MANTISSA_MASK;
        float magnitude = magnitudeOf(exponent, mantissa);
        boolean isNegative = (halfBits & SIGN_BIT) != 0;
        return isNegative ? -magnitude : magnitude;
    }

    static int fromFloat(float value) {
        int floatBits = Float.floatToIntBits(value);
        int sign = (floatBits >>> FLOAT_SIGN_TO_HALF_SIGN_SHIFT) & SIGN_BIT;
        float magnitude = Math.abs(value);
        if (Float.isNaN(value)) {
            return sign | QUIET_NAN_BITS;
        }
        if (magnitude >= FIRST_VALUE_ROUNDING_TO_INFINITY) {
            return sign | POSITIVE_INFINITY_BITS;
        }
        int exponent = ((floatBits >>> FLOAT_MANTISSA_BITS) & FLOAT_EXPONENT_MASK) - FLOAT_EXPONENT_BIAS;
        if (exponent < MIN_NORMAL_EXPONENT) {
            return sign | Math.round(magnitude * SUBNORMAL_STEPS_PER_UNIT);
        }
        return sign | roundToNearestEvenNormal(floatBits, exponent);
    }

    static float fromElevenBitFloat(int bits) {
        return fromUnsignedSmallFloat(bits, ELEVEN_BIT_FLOAT_MANTISSA_BITS);
    }

    static float fromTenBitFloat(int bits) {
        return fromUnsignedSmallFloat(bits, TEN_BIT_FLOAT_MANTISSA_BITS);
    }

    static int toElevenBitFloat(double value) {
        return toUnsignedSmallFloat(value, ELEVEN_BIT_FLOAT_MANTISSA_BITS);
    }

    static int toTenBitFloat(double value) {
        return toUnsignedSmallFloat(value, TEN_BIT_FLOAT_MANTISSA_BITS);
    }

    private static float magnitudeOf(int exponent, int mantissa) {
        if (exponent == 0) {
            return mantissa * SMALLEST_SUBNORMAL;
        }
        if (exponent == INFINITY_OR_NAN_EXPONENT) {
            return mantissa == 0 ? Float.POSITIVE_INFINITY : Float.NaN;
        }
        int floatExponent = exponent - EXPONENT_BIAS + FLOAT_EXPONENT_BIAS;
        return Float.intBitsToFloat(floatExponent << FLOAT_MANTISSA_BITS | mantissa << DROPPED_MANTISSA_BITS);
    }

    private static int roundToNearestEvenNormal(int floatBits, int exponent) {
        int floatMantissa = floatBits & FLOAT_MANTISSA_MASK;
        int half = (exponent + EXPONENT_BIAS) << MANTISSA_BITS | floatMantissa >>> DROPPED_MANTISSA_BITS;
        int droppedBits = floatMantissa & DROPPED_MANTISSA_MASK;
        boolean isOdd = (half & 1) != 0;
        boolean shouldRoundUp = droppedBits > DROPPED_MANTISSA_HALFWAY
                || droppedBits == DROPPED_MANTISSA_HALFWAY && isOdd;
        return shouldRoundUp ? half + 1 : half;
    }

    private static float fromUnsignedSmallFloat(int bits, int mantissaBits) {
        return toFloat(bits << (MANTISSA_BITS - mantissaBits));
    }

    private static int toUnsignedSmallFloat(double value, int mantissaBits) {
        int half = fromFloat((float) Math.max(0.0, value));
        return (half & MAGNITUDE_MASK) >>> (MANTISSA_BITS - mantissaBits);
    }
}

package dev.elifian.chaoslumen.common.pack.properties.macro;

record LumenIfExpressionValue(long integer, double real, boolean isIntegral) {
    static final LumenIfExpressionValue FALSE = ofInteger(0L);
    static final LumenIfExpressionValue TRUE = ofInteger(1L);

    static LumenIfExpressionValue ofInteger(long value) {
        return new LumenIfExpressionValue(value, value, true);
    }

    static LumenIfExpressionValue ofReal(double value) {
        return new LumenIfExpressionValue((long) value, value, false);
    }

    static LumenIfExpressionValue ofBoolean(boolean value) {
        return value ? TRUE : FALSE;
    }

    boolean isTrue() {
        if (this.isIntegral) {
            return this.integer != 0;
        }
        return this.real != 0.0;
    }

    long asIntegerOperand() {
        if (this.isIntegral) {
            return this.integer;
        }
        return isTrue() ? 1L : 0L;
    }

    double asReal() {
        return this.isIntegral ? this.integer : this.real;
    }

    LumenIfExpressionValue logicalNot() {
        return ofBoolean(!isTrue());
    }

    LumenIfExpressionValue negated() {
        return this.isIntegral ? ofInteger(-this.integer) : ofReal(-this.real);
    }

    LumenIfExpressionValue bitwiseNot() {
        return ofInteger(~asIntegerOperand());
    }

    LumenIfExpressionValue logicalOr(LumenIfExpressionValue other) {
        return ofBoolean(isTrue() || other.isTrue());
    }

    LumenIfExpressionValue logicalAnd(LumenIfExpressionValue other) {
        return ofBoolean(isTrue() && other.isTrue());
    }

    LumenIfExpressionValue bitwiseOr(LumenIfExpressionValue other) {
        return ofInteger(asIntegerOperand() | other.asIntegerOperand());
    }

    LumenIfExpressionValue bitwiseXor(LumenIfExpressionValue other) {
        return ofInteger(asIntegerOperand() ^ other.asIntegerOperand());
    }

    LumenIfExpressionValue bitwiseAnd(LumenIfExpressionValue other) {
        return ofInteger(asIntegerOperand() & other.asIntegerOperand());
    }

    LumenIfExpressionValue equalTo(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer == other.integer);
        }
        return ofBoolean(asReal() == other.asReal());
    }

    LumenIfExpressionValue notEqualTo(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer != other.integer);
        }
        return ofBoolean(asReal() != other.asReal());
    }

    LumenIfExpressionValue lessThan(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer < other.integer);
        }
        return ofBoolean(asReal() < other.asReal());
    }

    LumenIfExpressionValue greaterThan(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer > other.integer);
        }
        return ofBoolean(asReal() > other.asReal());
    }

    LumenIfExpressionValue lessThanOrEqualTo(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer <= other.integer);
        }
        return ofBoolean(asReal() <= other.asReal());
    }

    LumenIfExpressionValue greaterThanOrEqualTo(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer >= other.integer);
        }
        return ofBoolean(asReal() >= other.asReal());
    }

    LumenIfExpressionValue shiftedLeftBy(LumenIfExpressionValue distance) {
        return ofInteger(asIntegerOperand() << distance.asIntegerOperand());
    }

    LumenIfExpressionValue shiftedRightBy(LumenIfExpressionValue distance) {
        return ofInteger(asIntegerOperand() >> distance.asIntegerOperand());
    }

    LumenIfExpressionValue plus(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofInteger(this.integer + other.integer);
        }
        return ofReal(asReal() + other.asReal());
    }

    LumenIfExpressionValue minus(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofInteger(this.integer - other.integer);
        }
        return ofReal(asReal() - other.asReal());
    }

    LumenIfExpressionValue times(LumenIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofInteger(this.integer * other.integer);
        }
        return ofReal(asReal() * other.asReal());
    }

    LumenIfExpressionValue dividedBy(LumenIfExpressionValue divisor) throws ArithmeticException {
        if (areBothIntegral(divisor)) {
            return ofInteger(this.integer / divisor.integer);
        }
        return ofReal(asReal() / divisor.asReal());
    }

    LumenIfExpressionValue remainder(LumenIfExpressionValue divisor) throws ArithmeticException {
        return ofInteger(asIntegerOperand() % divisor.asIntegerOperand());
    }

    private boolean areBothIntegral(LumenIfExpressionValue other) {
        return this.isIntegral && other.isIntegral;
    }
}

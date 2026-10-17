package dev.elifian.avel.common.pack.properties.macro;

record AvelIfExpressionValue(long integer, double real, boolean isIntegral) {
    static final AvelIfExpressionValue FALSE = ofInteger(0L);
    static final AvelIfExpressionValue TRUE = ofInteger(1L);

    static AvelIfExpressionValue ofInteger(long value) {
        return new AvelIfExpressionValue(value, value, true);
    }

    static AvelIfExpressionValue ofReal(double value) {
        return new AvelIfExpressionValue((long) value, value, false);
    }

    static AvelIfExpressionValue ofBoolean(boolean value) {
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

    AvelIfExpressionValue logicalNot() {
        return ofBoolean(!isTrue());
    }

    AvelIfExpressionValue negated() {
        return this.isIntegral ? ofInteger(-this.integer) : ofReal(-this.real);
    }

    AvelIfExpressionValue bitwiseNot() {
        return ofInteger(~asIntegerOperand());
    }

    AvelIfExpressionValue logicalOr(AvelIfExpressionValue other) {
        return ofBoolean(isTrue() || other.isTrue());
    }

    AvelIfExpressionValue logicalAnd(AvelIfExpressionValue other) {
        return ofBoolean(isTrue() && other.isTrue());
    }

    AvelIfExpressionValue bitwiseOr(AvelIfExpressionValue other) {
        return ofInteger(asIntegerOperand() | other.asIntegerOperand());
    }

    AvelIfExpressionValue bitwiseXor(AvelIfExpressionValue other) {
        return ofInteger(asIntegerOperand() ^ other.asIntegerOperand());
    }

    AvelIfExpressionValue bitwiseAnd(AvelIfExpressionValue other) {
        return ofInteger(asIntegerOperand() & other.asIntegerOperand());
    }

    AvelIfExpressionValue equalTo(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer == other.integer);
        }
        return ofBoolean(asReal() == other.asReal());
    }

    AvelIfExpressionValue notEqualTo(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer != other.integer);
        }
        return ofBoolean(asReal() != other.asReal());
    }

    AvelIfExpressionValue lessThan(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer < other.integer);
        }
        return ofBoolean(asReal() < other.asReal());
    }

    AvelIfExpressionValue greaterThan(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer > other.integer);
        }
        return ofBoolean(asReal() > other.asReal());
    }

    AvelIfExpressionValue lessThanOrEqualTo(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer <= other.integer);
        }
        return ofBoolean(asReal() <= other.asReal());
    }

    AvelIfExpressionValue greaterThanOrEqualTo(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofBoolean(this.integer >= other.integer);
        }
        return ofBoolean(asReal() >= other.asReal());
    }

    AvelIfExpressionValue shiftedLeftBy(AvelIfExpressionValue distance) {
        return ofInteger(asIntegerOperand() << distance.asIntegerOperand());
    }

    AvelIfExpressionValue shiftedRightBy(AvelIfExpressionValue distance) {
        return ofInteger(asIntegerOperand() >> distance.asIntegerOperand());
    }

    AvelIfExpressionValue plus(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofInteger(this.integer + other.integer);
        }
        return ofReal(asReal() + other.asReal());
    }

    AvelIfExpressionValue minus(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofInteger(this.integer - other.integer);
        }
        return ofReal(asReal() - other.asReal());
    }

    AvelIfExpressionValue times(AvelIfExpressionValue other) {
        if (areBothIntegral(other)) {
            return ofInteger(this.integer * other.integer);
        }
        return ofReal(asReal() * other.asReal());
    }

    AvelIfExpressionValue dividedBy(AvelIfExpressionValue divisor) throws ArithmeticException {
        if (areBothIntegral(divisor)) {
            return ofInteger(this.integer / divisor.integer);
        }
        return ofReal(asReal() / divisor.asReal());
    }

    AvelIfExpressionValue remainder(AvelIfExpressionValue divisor) throws ArithmeticException {
        return ofInteger(asIntegerOperand() % divisor.asIntegerOperand());
    }

    private boolean areBothIntegral(AvelIfExpressionValue other) {
        return this.isIntegral && other.isIntegral;
    }
}

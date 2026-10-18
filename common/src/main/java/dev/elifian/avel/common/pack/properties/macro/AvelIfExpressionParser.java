package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import java.util.List;

final class AvelIfExpressionParser {
    private static final String TRUE_KEYWORD = "true";
    private static final String TYPE_SUFFIX_CHARACTERS = "uUlLfF";
    private static final String INTEGER_SUFFIX_CHARACTERS = "uUlL";
    private static final String HEXADECIMAL_PREFIX = "0x";
    private static final String UPPERCASE_HEXADECIMAL_PREFIX = "0X";
    private static final String OCTAL_PREFIX = "0";
    private static final int HEXADECIMAL_RADIX = 16;
    private static final int OCTAL_RADIX = 8;

    private final List<Token> tokens;
    private int position;

    AvelIfExpressionParser(List<Token> tokens) {
        this.tokens = tokens;
    }

    AvelIfExpressionValue parseCompleteExpression() {
        AvelIfExpressionValue value = parseConditional();
        if (this.position != this.tokens.size()) {
            throw new MalformedExpressionException();
        }
        return value;
    }

    private AvelIfExpressionValue parseConditional() {
        AvelIfExpressionValue condition = parseLogicalOr();
        if (!accept("?")) {
            return condition;
        }
        AvelIfExpressionValue whenTrue = parseConditional();
        expect(":");
        AvelIfExpressionValue whenFalse = parseConditional();
        return condition.isTrue() ? whenTrue : whenFalse;
    }

    private AvelIfExpressionValue parseLogicalOr() {
        AvelIfExpressionValue value = parseLogicalAnd();
        while (accept("||")) {
            value = value.logicalOr(parseLogicalAnd());
        }
        return value;
    }

    private AvelIfExpressionValue parseLogicalAnd() {
        AvelIfExpressionValue value = parseBitwiseOr();
        while (accept("&&")) {
            value = value.logicalAnd(parseBitwiseOr());
        }
        return value;
    }

    private AvelIfExpressionValue parseBitwiseOr() {
        AvelIfExpressionValue value = parseBitwiseXor();
        while (accept("|")) {
            value = value.bitwiseOr(parseBitwiseXor());
        }
        return value;
    }

    private AvelIfExpressionValue parseBitwiseXor() {
        AvelIfExpressionValue value = parseBitwiseAnd();
        while (accept("^")) {
            value = value.bitwiseXor(parseBitwiseAnd());
        }
        return value;
    }

    private AvelIfExpressionValue parseBitwiseAnd() {
        AvelIfExpressionValue value = parseEquality();
        while (accept("&")) {
            value = value.bitwiseAnd(parseEquality());
        }
        return value;
    }

    private AvelIfExpressionValue parseEquality() {
        AvelIfExpressionValue value = parseRelational();
        while (true) {
            if (accept("==")) {
                value = value.equalTo(parseRelational());
            } else if (accept("!=")) {
                value = value.notEqualTo(parseRelational());
            } else {
                return value;
            }
        }
    }

    private AvelIfExpressionValue parseRelational() {
        AvelIfExpressionValue value = parseShift();
        while (true) {
            if (accept("<")) {
                value = value.lessThan(parseShift());
            } else if (accept(">")) {
                value = value.greaterThan(parseShift());
            } else if (accept("<=")) {
                value = value.lessThanOrEqualTo(parseShift());
            } else if (accept(">=")) {
                value = value.greaterThanOrEqualTo(parseShift());
            } else {
                return value;
            }
        }
    }

    private AvelIfExpressionValue parseShift() {
        AvelIfExpressionValue value = parseAdditive();
        while (true) {
            if (accept("<<")) {
                value = value.shiftedLeftBy(parseAdditive());
            } else if (accept(">>")) {
                value = value.shiftedRightBy(parseAdditive());
            } else {
                return value;
            }
        }
    }

    private AvelIfExpressionValue parseAdditive() {
        AvelIfExpressionValue value = parseMultiplicative();
        while (true) {
            if (accept("+")) {
                value = value.plus(parseMultiplicative());
            } else if (accept("-")) {
                value = value.minus(parseMultiplicative());
            } else {
                return value;
            }
        }
    }

    private AvelIfExpressionValue parseMultiplicative() {
        AvelIfExpressionValue value = parseUnary();
        while (true) {
            if (accept("*")) {
                value = value.times(parseUnary());
            } else if (accept("/")) {
                value = value.dividedBy(parseUnary());
            } else if (accept("%")) {
                value = value.remainder(parseUnary());
            } else {
                return value;
            }
        }
    }

    private AvelIfExpressionValue parseUnary() {
        if (accept("!")) {
            return parseUnary().logicalNot();
        }
        if (accept("-")) {
            return parseUnary().negated();
        }
        if (accept("+")) {
            return parseUnary();
        }
        if (accept("~")) {
            return parseUnary().bitwiseNot();
        }
        if (accept("(")) {
            AvelIfExpressionValue value = parseConditional();
            expect(")");
            return value;
        }
        return parsePrimary();
    }

    private AvelIfExpressionValue parsePrimary() {
        if (this.position >= this.tokens.size() || this.tokens.get(this.position).isPunctuator()) {
            return AvelIfExpressionValue.ofBoolean(true);
        }
        Token token = this.tokens.get(this.position);
        this.position++;
        if (token.isNumber()) return parseNumberLiteral(token.text);
        if (token.isIdentifier()) return AvelIfExpressionValue.ofBoolean(token.text.equals(TRUE_KEYWORD));
        throw new MalformedExpressionException();
    }

    private static AvelIfExpressionValue parseNumberLiteral(String text) {
        try {
            if (text.startsWith(HEXADECIMAL_PREFIX) || text.startsWith(UPPERCASE_HEXADECIMAL_PREFIX)) {
                String digits = withoutSuffix(text, INTEGER_SUFFIX_CHARACTERS).substring(HEXADECIMAL_PREFIX.length());
                return AvelIfExpressionValue.ofInteger(Long.parseLong(digits, HEXADECIMAL_RADIX));
            }
            String literal = withoutSuffix(text, TYPE_SUFFIX_CHARACTERS);
            if (isFloatingPointLiteral(literal)) {
                return AvelIfExpressionValue.ofReal(Double.parseDouble(literal));
            }
            if (literal.length() > OCTAL_PREFIX.length() && literal.startsWith(OCTAL_PREFIX)) {
                String digits = literal.substring(OCTAL_PREFIX.length());
                return AvelIfExpressionValue.ofInteger(Long.parseLong(digits, OCTAL_RADIX));
            }
            return AvelIfExpressionValue.ofInteger(Long.parseLong(literal));
        } catch (NumberFormatException exception) {
            throw new MalformedExpressionException();
        }
    }

    private static String withoutSuffix(String literal, String suffixCharacters) {
        int end = literal.length();
        while (end > 0 && suffixCharacters.indexOf(literal.charAt(end - 1)) >= 0) {
            end--;
        }
        return literal.substring(0, end);
    }

    private static boolean isFloatingPointLiteral(String literal) {
        return literal.indexOf('.') >= 0 || literal.indexOf('e') >= 0 || literal.indexOf('E') >= 0;
    }

    private boolean accept(String punctuator) {
        if (this.position >= this.tokens.size() || !this.tokens.get(this.position).isPunctuator(punctuator)) {
            return false;
        }
        this.position++;
        return true;
    }

    private void expect(String punctuator) {
        if (!accept(punctuator)) {
            throw new MalformedExpressionException();
        }
    }

    static final class MalformedExpressionException extends RuntimeException {
        private MalformedExpressionException() {
            super(null, null, false, false);
        }
    }
}

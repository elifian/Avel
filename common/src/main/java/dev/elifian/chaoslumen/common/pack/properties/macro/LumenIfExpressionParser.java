package dev.elifian.chaoslumen.common.pack.properties.macro;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenMacroTable.Token;
import java.util.List;

final class LumenIfExpressionParser {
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

    LumenIfExpressionParser(List<Token> tokens) {
        this.tokens = tokens;
    }

    LumenIfExpressionValue parseCompleteExpression() {
        LumenIfExpressionValue value = parseConditional();
        if (this.position != this.tokens.size()) {
            throw new MalformedExpressionException();
        }
        return value;
    }

    private LumenIfExpressionValue parseConditional() {
        LumenIfExpressionValue condition = parseLogicalOr();
        if (!accept("?")) {
            return condition;
        }
        LumenIfExpressionValue whenTrue = parseConditional();
        expect(":");
        LumenIfExpressionValue whenFalse = parseConditional();
        return condition.isTrue() ? whenTrue : whenFalse;
    }

    private LumenIfExpressionValue parseLogicalOr() {
        LumenIfExpressionValue value = parseLogicalAnd();
        while (accept("||")) {
            value = value.logicalOr(parseLogicalAnd());
        }
        return value;
    }

    private LumenIfExpressionValue parseLogicalAnd() {
        LumenIfExpressionValue value = parseBitwiseOr();
        while (accept("&&")) {
            value = value.logicalAnd(parseBitwiseOr());
        }
        return value;
    }

    private LumenIfExpressionValue parseBitwiseOr() {
        LumenIfExpressionValue value = parseBitwiseXor();
        while (accept("|")) {
            value = value.bitwiseOr(parseBitwiseXor());
        }
        return value;
    }

    private LumenIfExpressionValue parseBitwiseXor() {
        LumenIfExpressionValue value = parseBitwiseAnd();
        while (accept("^")) {
            value = value.bitwiseXor(parseBitwiseAnd());
        }
        return value;
    }

    private LumenIfExpressionValue parseBitwiseAnd() {
        LumenIfExpressionValue value = parseEquality();
        while (accept("&")) {
            value = value.bitwiseAnd(parseEquality());
        }
        return value;
    }

    private LumenIfExpressionValue parseEquality() {
        LumenIfExpressionValue value = parseRelational();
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

    private LumenIfExpressionValue parseRelational() {
        LumenIfExpressionValue value = parseShift();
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

    private LumenIfExpressionValue parseShift() {
        LumenIfExpressionValue value = parseAdditive();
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

    private LumenIfExpressionValue parseAdditive() {
        LumenIfExpressionValue value = parseMultiplicative();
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

    private LumenIfExpressionValue parseMultiplicative() {
        LumenIfExpressionValue value = parseUnary();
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

    private LumenIfExpressionValue parseUnary() {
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
            LumenIfExpressionValue value = parseConditional();
            expect(")");
            return value;
        }
        return parsePrimary();
    }

    private LumenIfExpressionValue parsePrimary() {
        if (this.position >= this.tokens.size()) {
            throw new MalformedExpressionException();
        }
        Token token = this.tokens.get(this.position);
        this.position++;
        if (token.isNumber()) {
            return parseNumberLiteral(token.text);
        }
        if (token.isIdentifier()) {
            return LumenIfExpressionValue.ofBoolean(token.text.equals(TRUE_KEYWORD));
        }
        throw new MalformedExpressionException();
    }

    private static LumenIfExpressionValue parseNumberLiteral(String text) {
        try {
            if (text.startsWith(HEXADECIMAL_PREFIX) || text.startsWith(UPPERCASE_HEXADECIMAL_PREFIX)) {
                String digits = withoutSuffix(text, INTEGER_SUFFIX_CHARACTERS).substring(HEXADECIMAL_PREFIX.length());
                return LumenIfExpressionValue.ofInteger(Long.parseLong(digits, HEXADECIMAL_RADIX));
            }
            String literal = withoutSuffix(text, TYPE_SUFFIX_CHARACTERS);
            if (isFloatingPointLiteral(literal)) {
                return LumenIfExpressionValue.ofReal(Double.parseDouble(literal));
            }
            if (literal.length() > OCTAL_PREFIX.length() && literal.startsWith(OCTAL_PREFIX)) {
                String digits = literal.substring(OCTAL_PREFIX.length());
                return LumenIfExpressionValue.ofInteger(Long.parseLong(digits, OCTAL_RADIX));
            }
            return LumenIfExpressionValue.ofInteger(Long.parseLong(literal));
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

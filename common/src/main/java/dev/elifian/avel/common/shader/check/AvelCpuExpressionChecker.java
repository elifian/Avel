package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.host.AvelExpressionFunction;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

/**
 * Checks the CPU expression of a {@code uniform x = ...;} declaration before the pack runs: syntax, function names and
 * argument counts, names in scope, and the component counts the evaluator broadcasts and swizzles. The grammar is the one
 * of the runtime evaluator, read the same way, and a value is only its component count because the evaluator holds
 * every number as a float.
 */
public final class AvelCpuExpressionChecker {
    private static final int UNKNOWN = 0;
    private static final int MAX_VECTOR_COMPONENTS = 4;
    private static final int MATRIX_COMPONENTS = MAX_VECTOR_COMPONENTS * MAX_VECTOR_COMPONENTS;
    private static final char END_OF_INPUT = '\0';
    private static final String[] COMPARISON_OPERATORS = {"<=", ">=", "<", ">"};
    private static final String[] ADDITIVE_OPERATORS = {"+", "-"};
    private static final String[] MULTIPLICATIVE_OPERATORS = {"*", "/", "%"};
    private static final String[] COMPONENT_NAME_SETS = {"xyzw", "rgba", "stpq"};

    /** Resolves a name an expression reads: another uniform or a constant. Returns null when the name is not in scope. */
    public interface Scope {
        Numeric lookup(String name);
    }

    private record Value(int width, boolean isConstant) {
    }

    private record Issue(int offset, String message) {
    }

    private static final class SyntaxError extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final int offset;

        SyntaxError(int offset, String message) {
            super(message, null, false, false);
            this.offset = offset;
        }
    }

    private AvelCpuExpressionChecker() {
    }

    /**
     * Returns the problems of {@code expression}, the text after the {@code =} of the declaration that starts at
     * {@code location}, as the initializer of a uniform of type {@code declared}.
     */
    public static List<AvelShaderProblem> check(String expression, AvelShaderLocation location, Scope scope, Numeric declared) {
        List<Issue> issues = new ArrayList<>();
        Parser parser = new Parser(expression, scope, issues);
        try {
            Value value = parser.parseExpression();
            boolean fits = value.width == UNKNOWN || value.width == 1 || value.width == declared.componentCount();
            if (!fits) issues.add(new Issue(expression.length(), "the expression has " + value.width + " components but the uniform is " + declared));
        } catch (SyntaxError error) {
            issues.add(new Issue(error.offset, error.getMessage() + " at position " + error.offset));
        }
        List<AvelShaderProblem> problems = new ArrayList<>();
        for (Issue issue : issues) {
            int line = location.line() + (int) expression.substring(0, Math.min(issue.offset, expression.length())).chars().filter(character -> character == '\n').count();
            problems.add(new AvelShaderProblem(new AvelShaderLocation(location.file(), line), issue.message));
        }
        return problems;
    }

    /** Returns the message of the syntax error the evaluator reports for this text, or null when it parses. */
    public static String syntaxError(String expression) {
        try {
            new Parser(expression, name -> AvelShaderType.FLOAT, new ArrayList<>()).parseExpression();
            return null;
        } catch (SyntaxError error) {
            return error.getMessage() + " at position " + error.offset;
        }
    }

    private static final class Parser {
        private final String text;
        private final Scope scope;
        private final List<Issue> issues;
        private int position;

        Parser(String text, Scope scope, List<Issue> issues) {
            this.text = text;
            this.scope = scope;
            this.issues = issues;
        }

        Value parseExpression() {
            Value expression = this.parseLogicalOr();
            this.skipWhitespace();
            if (this.position < this.text.length()) throw this.errorHere("Unexpected '" + this.text.charAt(this.position) + "'");
            return expression;
        }

        private Value parseLogicalOr() {
            Value left = this.parseLogicalAnd();
            while (this.consumeIfPresent("||")) {
                this.parseLogicalAnd();
                left = new Value(1, false);
            }
            return left;
        }

        private Value parseLogicalAnd() {
            Value left = this.parseEquality();
            while (this.consumeIfPresent("&&")) {
                this.parseEquality();
                left = new Value(1, false);
            }
            return left;
        }

        private Value parseEquality() {
            Value left = this.parseComparison();
            while (this.consumeIfPresent("==") || this.consumeIfPresent("!=")) {
                this.broadcast(left.width, this.parseComparison().width);
                left = new Value(1, false);
            }
            return left;
        }

        private Value parseComparison() {
            return this.parseLeftAssociative(COMPARISON_OPERATORS, this::parseAdditive);
        }

        private Value parseAdditive() {
            return this.parseLeftAssociative(ADDITIVE_OPERATORS, this::parseMultiplicative);
        }

        private Value parseMultiplicative() {
            return this.parseLeftAssociative(MULTIPLICATIVE_OPERATORS, this::parseUnary);
        }

        private Value parseLeftAssociative(String[] operators, Supplier<Value> parseOperand) {
            Value left = parseOperand.get();
            while (this.consumeOperator(operators)) left = new Value(this.broadcast(left.width, parseOperand.get().width), false);
            return left;
        }

        private Value parseUnary() {
            if (this.consumeIfPresent("-")) {
                Value operand = this.parseUnary();
                return new Value(operand.width, operand.isConstant && operand.width == 1);
            }
            if (this.consumeIfPresent("+")) return this.parseUnary();
            boolean isLogicalNot = this.peekCharacter() == '!' && !this.text.startsWith("!=", this.position);
            if (isLogicalNot) {
                this.position++;
                this.parseUnary();
                return new Value(1, false);
            }
            return this.parseComponentSelections();
        }

        private Value parseComponentSelections() {
            Value value = this.parsePrimary();
            while (this.peekCharacter() == '.') {
                this.position++;
                int suffixStart = this.position;
                boolean isNumericIndex = this.hasDigitAt(this.position);
                String suffix = this.readWhile(isNumericIndex ? Character::isDigit : Character::isLetter);
                value = isNumericIndex ? this.selectIndex(value, suffix, suffixStart) : this.selectLetters(value, suffix, suffixStart);
            }
            return value;
        }

        private Value selectIndex(Value source, String suffix, int suffixStart) {
            if (suffix.length() != 1 || suffix.charAt(0) - '0' >= MAX_VECTOR_COMPONENTS) throw this.errorAt(suffixStart, "Invalid component index '." + suffix + "'");
            if (source.width == MATRIX_COMPONENTS) return new Value(MAX_VECTOR_COMPONENTS, false);
            this.requireComponent(source.width, suffix.charAt(0) - '0', suffix);
            return new Value(1, false);
        }

        private Value selectLetters(Value source, String suffix, int suffixStart) {
            if (suffix.isEmpty() || suffix.length() > MAX_VECTOR_COMPONENTS) throw this.errorAt(suffixStart, "Invalid component selection '." + suffix + "'");
            String componentNames = componentNameSetStartingWith(suffix.charAt(0));
            for (int i = 0; i < suffix.length(); i++) {
                int component = componentNames == null ? -1 : componentNames.indexOf(suffix.charAt(i));
                if (component < 0) throw this.errorAt(suffixStart, "Invalid component selection '." + suffix + "'");
                this.requireComponent(source.width, component, suffix);
            }
            return new Value(suffix.length(), false);
        }

        private void requireComponent(int width, int component, String suffix) {
            if (width != UNKNOWN && component >= width) this.issue("." + suffix + " on a " + width + "-component value");
        }

        private static String componentNameSetStartingWith(char firstLetter) {
            for (String componentNames : COMPONENT_NAME_SETS) {
                if (componentNames.indexOf(firstLetter) >= 0) return componentNames;
            }
            return null;
        }

        private Value parsePrimary() {
            char next = this.peekCharacter();
            if (next == END_OF_INPUT) throw this.errorHere("Unexpected end of expression");
            if (next == '(') return this.parseParenthesized();
            if (Character.isDigit(next) || next == '.' && this.hasDigitAt(this.position + 1)) return this.parseNumber();
            if (Character.isLetter(next) || next == '_') return this.parseNameOrCall();
            throw this.errorHere("Unexpected '" + next + "'");
        }

        private Value parseParenthesized() {
            this.position++;
            Value inner = this.parseLogicalOr();
            this.expectCharacter(')');
            return inner;
        }

        private Value parseNameOrCall() {
            int nameStart = this.position;
            String name = this.readWhile(Parser::isIdentifierPart);
            if (this.peekCharacter() == '(') {
                this.position++;
                return this.parseCall(name, nameStart);
            }
            return this.namedValue(name);
        }

        private Value namedValue(String name) {
            if (name.equals("pi") || name.equals("true") || name.equals("false")) return new Value(1, true);
            Numeric type = this.scope.lookup(name);
            if (type == null) {
                this.issue("unknown name '" + name + "'");
                return new Value(UNKNOWN, false);
            }
            return new Value(type.componentCount(), false);
        }

        private Value parseCall(String name, int nameStart) {
            AvelExpressionFunction function = AvelExpressionFunction.named(name);
            if (function == null) throw this.errorAt(nameStart, "Unknown function '" + name + "'");
            List<Value> arguments = this.parseArgumentList();
            if (!function.acceptsArgumentCount(arguments.size())) throw this.errorAt(nameStart, "Wrong argument count " + arguments.size() + " for " + name + "()");
            return new Value(this.resultWidth(function, arguments), false);
        }

        private List<Value> parseArgumentList() {
            List<Value> arguments = new ArrayList<>();
            if (this.peekCharacter() != ')') {
                do {
                    arguments.add(this.parseLogicalOr());
                } while (this.consumeIfPresent(","));
            }
            this.expectCharacter(')');
            return arguments;
        }

        private int resultWidth(AvelExpressionFunction function, List<Value> arguments) {
            return switch (function) {
                case IF -> this.branchWidth(arguments);
                case SMOOTH -> this.smoothTarget(arguments).width;
                case VEC2, IVEC2, BVEC2 -> this.constructedWidth(function, arguments, 2);
                case VEC3, IVEC3, BVEC3 -> this.constructedWidth(function, arguments, 3);
                case VEC4, IVEC4, BVEC4 -> this.constructedWidth(function, arguments, 4);
                case LENGTH, NOT, AND, OR -> 1;
                case IN -> {
                    for (Value candidate : arguments.subList(1, arguments.size())) this.broadcast(arguments.get(0).width, candidate.width);
                    yield 1;
                }
                case RANDOM, RANDOM_INT, EQUALS, BETWEEN, DOT, DISTANCE, NOT_EQUALS -> {
                    this.broadcastAll(arguments);
                    yield 1;
                }
                default -> this.broadcastAll(arguments);
            };
        }

        private int broadcastAll(List<Value> arguments) {
            int width = 1;
            for (Value argument : arguments) width = this.broadcast(width, argument.width);
            return width;
        }

        private int branchWidth(List<Value> arguments) {
            int width = UNKNOWN;
            for (int i = 1; i < arguments.size(); i += 2) width = this.sameBranchWidth(width, arguments.get(i).width);
            return this.sameBranchWidth(width, arguments.get(arguments.size() - 1).width);
        }

        private int sameBranchWidth(int width, int branchWidth) {
            if (width == UNKNOWN) return branchWidth;
            if (branchWidth != UNKNOWN && branchWidth != width) this.issue("if() branches have " + width + " and " + branchWidth + " components");
            return width;
        }

        /** A leading constant of a call with more than one argument is the call-site id, as the evaluator reads it. */
        private Value smoothTarget(List<Value> arguments) {
            int count = arguments.size();
            boolean hasCallSiteId = count == 4 || count > 1 && arguments.get(0).isConstant;
            return arguments.get(hasCallSiteId ? 1 : 0);
        }

        private int constructedWidth(AvelExpressionFunction function, List<Value> arguments, int size) {
            boolean isSingleScalar = arguments.size() == 1 && arguments.get(0).width == 1;
            int supplied = 0;
            boolean isKnown = true;
            for (Value argument : arguments) {
                supplied += argument.width;
                isKnown &= argument.width != UNKNOWN;
            }
            if (!isSingleScalar && isKnown && supplied < size) this.issue(function.scriptName() + "() needs " + size + " components, got " + supplied);
            return size;
        }

        private int broadcast(int width, int other) {
            if (width == UNKNOWN) return other;
            if (width == other || other == 1 || other == UNKNOWN) return width;
            if (width == 1) return other;
            this.issue("Mismatched vector sizes " + width + " and " + other);
            return UNKNOWN;
        }

        private Value parseNumber() {
            int numberStart = this.position;
            this.skipDigits();
            if (this.hasCharacterAt(this.position, '.')) {
                this.position++;
                this.skipDigits();
            }
            this.skipExponent();
            int numberEnd = this.position;
            if (this.hasCharacterAt(this.position, 'f') || this.hasCharacterAt(this.position, 'F')) this.position++;
            if (this.position < this.text.length() && isIdentifierPart(this.text.charAt(this.position))) throw this.errorAt(numberStart, "Malformed number");
            try {
                Float.parseFloat(this.text.substring(numberStart, numberEnd));
            } catch (NumberFormatException exception) {
                throw this.errorAt(numberStart, "Malformed number");
            }
            return new Value(1, true);
        }

        private void skipExponent() {
            if (!this.hasCharacterAt(this.position, 'e') && !this.hasCharacterAt(this.position, 'E')) return;
            int exponentDigitsStart = this.position + 1;
            if (this.hasCharacterAt(exponentDigitsStart, '+') || this.hasCharacterAt(exponentDigitsStart, '-')) exponentDigitsStart++;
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
            while (this.position < this.text.length() && isPartOfToken.test(this.text.charAt(this.position))) this.position++;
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
            if (!this.text.startsWith(token, this.position)) return false;
            this.position += token.length();
            return true;
        }

        private boolean consumeOperator(String[] candidates) {
            for (String candidate : candidates) {
                if (this.consumeIfPresent(candidate)) return true;
            }
            return false;
        }

        private void expectCharacter(char expected) {
            if (this.peekCharacter() != expected) throw this.errorHere("Expected '" + expected + "'");
            this.position++;
        }

        private void issue(String message) {
            this.issues.add(new Issue(this.position, message));
        }

        private SyntaxError errorHere(String message) {
            return this.errorAt(this.position, message);
        }

        private SyntaxError errorAt(int offset, String message) {
            return new SyntaxError(offset, message);
        }
    }
}

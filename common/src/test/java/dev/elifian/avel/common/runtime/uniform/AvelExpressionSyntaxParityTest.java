package dev.elifian.avel.common.runtime.uniform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.shader.check.AvelCpuExpressionChecker;
import dev.elifian.avel.common.shader.host.AvelExpressionFunction;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The shader checker must accept exactly the text the evaluator parses, so a pack never passes one and fails the other. */
final class AvelExpressionSyntaxParityTest {
    private static final List<String> EXPRESSIONS = List.of(
            "1", "1.", ".5", "1e3", "1e", "1e+", "2x", "1.x", "0.5f", "1F", "x", "_a1", "a b", "", " ", "(", ")", "()", "(1", "1)", "1 +", "+ 1", "- - 1", "--x", "!x", "!!x", "!=x", "x != y", "x == y == z", "x = y",
            "x.x", "x.xy", "x.xyzw", "x.xyzwx", "x.rgb", "x.xg", "x.stpq", "x.q", "x.", "x.0", "x.3", "x.4", "x.10", "x .y", "1.5.x", "(x).y.z",
            "a && b || c", "a || b && c", "a < b <= c", "a >= b > c", "a % b / c * d", "a & b", "a | b", "a ^ b", "a ? b : c", "a ,b", "x $ y", "pi", "true && false", "PI",
            "sin(1)", "sin(1,)", "sin(,1)", "sin( 1 )", "sin (1)", "sin(1) (2)", "sin", "sin(", "wobble(1)", "SIN(1)", "if(1, 2, 3)", "if(1, 2)", "if(1, 2, 3, 4)", "if(1, 2, 3, 4, 5)", "smooth(7, x, 2, 4)", "smooth(x)", "smooth(x, 1, 2)", "smooth(1, x)", "smooth()", "smooth(1, 2, 3, 4, 5)",
            "negate(1)", "add(1, 2)", "add(1)", "not(1)", "not(1, 2)", "and(1, 2)", "lessThanOrEquals(1, 2)", "notEquals(1, 2)", "remainder(1, 2, 3)",
            "vec3(1)", "vec3(1, 2)", "ivec2(1.5, 2)", "bvec4(1, 0, 1, 0)", "vec4(vec2(1, 2), 3, 4)", "if(a == 1, 2.0, a == 2, 3.0, 4.0)", "in(x, 1, 2, 3)", "in(x)", "randomInt()", "randomInt(1, 2, 3)", "random(1, 2)");

    private static boolean evaluatorParses(String expression) {
        try {
            AvelExpression.parse(expression);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static List<String> everyFunctionAtEveryArgumentCount() {
        List<String> expressions = new ArrayList<>();
        for (AvelExpressionFunction function : AvelExpressionFunction.values()) {
            for (int count = 0; count <= 6; count++) expressions.add(function.scriptName() + "(" + "1, ".repeat(Math.max(0, count - 1)) + (count > 0 ? "1" : "") + ")");
        }
        return expressions;
    }

    @Test
    void checkerAndEvaluatorAcceptTheSameText() {
        List<String> expressions = new ArrayList<>(EXPRESSIONS);
        expressions.addAll(everyFunctionAtEveryArgumentCount());
        List<String> disagreements = new ArrayList<>();
        for (String expression : expressions) {
            boolean checkerAccepts = AvelCpuExpressionChecker.syntaxError(expression) == null;
            if (checkerAccepts != evaluatorParses(expression)) disagreements.add(expression + " (checker " + (checkerAccepts ? "accepts" : "rejects") + ")");
        }
        assertEquals(List.of(), disagreements);
    }
}

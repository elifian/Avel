package dev.elifian.avel.common.shader.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class AvelCpuExpressionCheckerTest {
    private static final Map<String, Numeric> NAMES = Map.of("biome", AvelShaderType.INT, "rain", AvelShaderType.FLOAT, "sun", Numeric.vector(Scalar.FLOAT, 3), "view", Numeric.matrix(4, 4));

    private static List<String> problems(String expression, Numeric declared) {
        return AvelCpuExpressionChecker.check(expression, new AvelShaderLocation("pack.avsl", 10), NAMES::get, declared).stream().map(problem -> problem.location() + ": " + problem.message()).toList();
    }

    @Test
    void acceptsTheExpressionsPacksWrite() {
        for (String expression : List.of("smooth(11, if(in(biome, 2, 3), 1.0, 0.0), 8, 8)", "smooth(rain, 0.05, 1.6)", "clamp(rain * 2 - 0.5, 0, 1)", "sun * 2.0 + vec3(0.1)", "sun.xy", "view.2.x", "!(biome == 3) && rain >= .5e1f", "-pi / 2", "if(rain > 0.5, sun, rain > 0.1, sun * 0.5, vec3(0))")) {
            assertEquals(List.of(), problems(expression, Numeric.vector(Scalar.FLOAT, 3)).stream().filter(problem -> !problem.contains("components but")).toList(), expression);
        }
    }

    @Test
    void reportsFunctionAndNameErrorsWithTheirLine() {
        assertEquals(List.of("pack.avsl:10: Unknown function 'wobble' at position 0"), problems("wobble(rain)", AvelShaderType.FLOAT));
        assertEquals(List.of("pack.avsl:10: Wrong argument count 3 for sin() at position 0"), problems("sin(1, 2, 3)", AvelShaderType.FLOAT));
        assertEquals(List.of("pack.avsl:11: unknown name 'storm'"), problems("rain +\n storm", AvelShaderType.FLOAT));
    }

    @Test
    void reportsComponentMismatchesTheEvaluatorWouldThrowOn() {
        assertEquals(List.of("pack.avsl:10: Mismatched vector sizes 3 and 2"), problems("sun + vec2(1, 2)", Numeric.vector(Scalar.FLOAT, 3)));
        assertEquals(List.of("pack.avsl:10: .y on a 1-component value"), problems("rain.y", AvelShaderType.FLOAT));
        assertEquals(List.of("pack.avsl:10: vec3() needs 3 components, got 2"), problems("vec3(1, vec2(2, 3).x)", Numeric.vector(Scalar.FLOAT, 3)));
        assertEquals(List.of("pack.avsl:10: if() branches have 3 and 1 components"), problems("if(rain > 0.5, sun, 1.0)", Numeric.vector(Scalar.FLOAT, 3)));
    }

    @Test
    void reportsAResultThatDoesNotFitTheDeclaredType() {
        assertEquals(List.of("pack.avsl:10: the expression has 3 components but the uniform is vec2"), problems("sun", Numeric.vector(Scalar.FLOAT, 2)));
        assertEquals(List.of(), problems("rain", Numeric.vector(Scalar.FLOAT, 2)));
    }

    @Test
    void syntaxErrorsStopTheExpression() {
        assertNotNull(AvelCpuExpressionChecker.syntaxError("1 +"));
        assertNotNull(AvelCpuExpressionChecker.syntaxError("rain.xg"));
        assertNotNull(AvelCpuExpressionChecker.syntaxError("2x"));
        assertNull(AvelCpuExpressionChecker.syntaxError("rain != 1"));
    }
}

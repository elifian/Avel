package dev.elifian.chaoslumen.common.runtime.uniform;

import java.util.Map;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class LumenExpressionTest {
    private static final float EPSILON = 1.0e-4F;

    @Test
    void operatorPrecedence() {
        assertScalar(11.0F, "2 + 3 * 4 - 6 / 2");
        assertScalar(-4.0F, "-2 * 3 + 10 % 4");
        assertScalar(20.0F, "(2 + 3) * 4");
        assertScalar(1.0F, "1 + 2 * 3 == 7 && !(2 < 1)");
        assertScalar(1.0F, "true || false && false");
        assertScalar(0.0F, "1 + 1 > 2");
        assertScalar(1.0F, "3 >= 1 + 2 == 2 > 1");
        assertScalar(2.0F, "-(-2)");
    }

    @Test
    void constants() {
        assertScalar(0.001F, "1e-3");
        assertScalar((float) Math.PI, "pi");
        assertScalar((float) Math.PI, "radians(180)");
        assertScalar(180.0F, "degrees(pi)");
    }

    @Test
    void fractions() {
        assertScalar(0.75F, "frac(-1.25)");
        assertScalar(0.75F, "fmod(-1.25, 1)");
        assertScalar(-2.0F, "toInt(-2.7)");
        assertScalar(-1.0F, "sign(-3)");
        assertScalar(0.0F, "edge(1, 0.5)");
    }

    @Test
    void logsAndMax() {
        assertScalar(3.0F, "log(2, 8)");
        assertScalar(3.0F, "log10(1000)");
        assertScalar(100.0F, "exp10(2)");
        assertScalar(3.0F, "max(1, 3, 2)");
    }

    @Test
    void ifBranches() {
        LumenExpression expression = LumenExpression.parse("if(x < 0, 10, x < 1, 20, 30)");
        assertEquals(10.0F, expression.evaluate(scope("x", -1.0F), 0.0F)[0]);
        assertEquals(20.0F, expression.evaluate(scope("x", 0.5F), 0.0F)[0]);
        assertEquals(30.0F, expression.evaluate(scope("x", 2.0F), 0.0F)[0]);
    }

    @Test
    void matrixIndex() {
        float[] translation = new Matrix4f().translation(7.0F, 8.0F, 9.0F).get(new float[16]);
        LumenExpression.Scope scope = Map.of("m", translation)::get;
        assertArrayEquals(new float[] {8.0F}, evaluate("m.3.1", scope), EPSILON);
        assertArrayEquals(new float[] {1.0F}, evaluate("m.1.1", scope), EPSILON);
        assertArrayEquals(new float[] {9.0F}, evaluate("m.3.z", scope), EPSILON);
    }

    @Test
    void vectorBroadcast() {
        LumenExpression.Scope scope = scope("v", 4.0F, 5.0F, 6.0F);
        assertArrayEquals(new float[] {3.0F, 5.0F, 7.0F}, evaluate("vec3(1, 2, 3) * 2 + 1", scope), EPSILON);
        assertArrayEquals(new float[] {0.0F, 1.0F, 2.0F, 1.0F}, evaluate("vec4(v - 4, 1)", scope), EPSILON);
        assertArrayEquals(new float[] {1.0F, 1.0F}, evaluate("vec2(1)", scope), EPSILON);
    }

    @Test
    void swizzle() {
        LumenExpression.Scope scope = scope("v", 4.0F, 5.0F, 6.0F);
        assertArrayEquals(new float[] {5.0F}, evaluate("v.y", scope), EPSILON);
        assertArrayEquals(new float[] {6.0F, 4.0F}, evaluate("v.br", scope), EPSILON);
        assertArrayEquals(new float[] {6.0F}, evaluate("(vec3(1, 2, 3) * 2).z", scope), EPSILON);
        assertArrayEquals(new float[] {3.0F}, evaluate("vec3(1, 2, 3).2", scope), EPSILON);
    }

    @Test
    void vectorFunctions() {
        LumenExpression.Scope scope = scope("v", 4.0F, 5.0F, 6.0F);
        assertArrayEquals(new float[] {15.0F}, evaluate("dot(v, vec3(1))", scope), EPSILON);
        assertArrayEquals(new float[] {5.0F}, evaluate("length(vec2(3, 4))", scope), EPSILON);
        assertArrayEquals(new float[] {1.0F}, evaluate("v == vec3(4, 5, 6) && v != 4", scope), EPSILON);
    }

    @Test
    void vectorWidthMismatch() {
        LumenExpression.Scope scope = scope("v", 4.0F, 5.0F, 6.0F);
        assertThrows(IllegalStateException.class, () -> evaluate("vec2(1, 2) + v", scope));
    }

    @Test
    void integerVectors() {
        assertArrayEquals(new float[] {1.0F, -1.0F, 2.0F}, evaluate("ivec3(1.9, -1.9, 2)", name -> null), EPSILON);
        assertArrayEquals(new float[] {0.0F, 1.0F}, evaluate("bvec2(0, 3)", name -> null), EPSILON);
    }

    @Test
    void operatorFunctions() {
        assertScalar(7.0F, "add(1, multiply(2, 3))");
        assertScalar(0.0F, "not(lessThan(1, 2))");
        assertScalar(0.0F, "equals(1, 1.05)");
        assertScalar(1.0F, "equals(1, 1.05, 0.1)");
    }

    @Test
    void smoothRises() {
        float[] target = {5.0F};
        LumenExpression expression = LumenExpression.parse("smooth(7, x, 2, 4)");
        LumenExpression.Scope scope = Map.of("x", target)::get;
        assertEquals(5.0F, expression.evaluate(scope, 0.05F)[0], EPSILON);

        target[0] = 6.0F;
        for (int frame = 0; frame < 3; frame++) {
            expression.evaluate(scope, 0.05F);
        }
        assertEquals(5.5F, expression.evaluate(scope, 0.05F)[0], EPSILON);
        for (int frame = 0; frame < 3; frame++) {
            expression.evaluate(scope, 0.05F);
        }
        assertEquals(5.75F, expression.evaluate(scope, 0.05F)[0], EPSILON);
    }

    @Test
    void smoothFalls() {
        float[] target = {6.0F};
        LumenExpression expression = LumenExpression.parse("smooth(7, x, 2, 4)");
        LumenExpression.Scope scope = Map.of("x", target)::get;
        assertEquals(6.0F, expression.evaluate(scope, 0.05F)[0], EPSILON);

        target[0] = 5.0F;
        for (int frame = 0; frame < 7; frame++) {
            expression.evaluate(scope, 0.05F);
        }
        assertEquals(5.5F, expression.evaluate(scope, 0.05F)[0], EPSILON);
    }

    @Test
    void parseErrors() {
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("1 + * 2"));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("max(1"));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("foo(1)"));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("if(1, 2)"));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("1 2"));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("v.k"));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse(""));
        assertThrows(IllegalArgumentException.class, () -> LumenExpression.parse("1 = 1"));
    }

    @Test
    void unknownVariable() {
        LumenExpression expression = LumenExpression.parse("1 + missingValue");
        assertThrows(IllegalStateException.class, () -> expression.evaluate(name -> null, 0.0F));
    }

    private static LumenExpression.Scope scope(String name, float... values) {
        return Map.of(name, values)::get;
    }

    private static float[] evaluate(String text, LumenExpression.Scope scope) {
        return LumenExpression.parse(text).evaluate(scope, 0.0F);
    }

    private static void assertScalar(float expected, String text) {
        assertArrayEquals(new float[] {expected}, evaluate(text, name -> null), EPSILON);
    }
}

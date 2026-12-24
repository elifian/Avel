package dev.elifian.avel.common.shader.syntax;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Expression;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AvelShaderParserTest {
    @ParameterizedTest
    @CsvSource(delimiterString = " => ", value = {
            "a + b * c => (a + (b * c))",
            "a - b - c => ((a - b) - c)",
            "a || b && c => (a || (b && c))",
            "a ^^ b || c => ((a ^^ b) || c)",
            "a | b ^ c & d => (a | (b ^ (c & d)))",
            "a == b < c => (a == (b < c))",
            "a << 1 < b => ((a << 1) < b)",
            "a = b = c => (a = (b = c))",
            "a += b ? c : d => (a += (b ? c : d))",
            "a ? b : c ? d : e => (a ? b : (c ? d : e))",
            "-a.x++ => (-((a.x)++))",
            "!f(a, b)[i] => (!(f(a, b))[i])",
            "a, b = c => (a , (b = c))",
            "float[](1.0, 2.0).length() => (float[](1.0, 2.0)).length()",
    })
    void precedenceAndAssociativity(String source, String expected) {
        List<AvelShaderProblem> problems = new ArrayList<>();
        AvelShaderSyntax.File file = AvelShaderParser.parse("test.avsl", "void f() { " + source + "; }", problems);
        assertEquals(List.of(), problems);
        AvelShaderSyntax.Function function = (AvelShaderSyntax.Function) file.declarations().get(0);
        AvelShaderSyntax.ExpressionStatement statement = (AvelShaderSyntax.ExpressionStatement) function.body().statements().get(0);
        assertEquals(expected, render(statement.expression()));
    }

    @Test
    void recoversAndReportsEveryBrokenDeclarationWithItsLine() {
        List<AvelShaderProblem> problems = new ArrayList<>();
        AvelShaderSyntax.File file = AvelShaderParser.parse("test.avsl", """
                const float A = ;
                float good() { return 1.0; }
                void broken() {
                    float x = 1.0
                    x = 2.0;
                }
                raw { anything }
                float alsoGood() { return 2.0; }
                """, problems);
        List<Integer> lines = problems.stream().map(problem -> problem.location().line()).toList();
        assertEquals(List.of(1, 5, 7), lines, problems::toString);
        List<String> names = new ArrayList<>();
        for (AvelShaderSyntax.Declaration declaration : file.declarations()) {
            if (declaration instanceof AvelShaderSyntax.Function function) names.add(function.name());
        }
        assertTrue(names.containsAll(List.of("good", "alsoGood")), names::toString);
    }

    @Test
    void passNamesAreOneWord() {
        List<AvelShaderProblem> problems = new ArrayList<>();
        AvelShaderParser.parse("test.avsl", "const float A = 1.0;\npass composite.bloom {\n    fragment { }\n}\n", problems);
        assertEquals(List.of("2: a pass name is one word; Iris slot names like composite.bloom are gone, the pass order is the order of the pass blocks"), problems.stream().map(problem -> problem.location().line() + ": " + problem.message()).toList());
    }

    @Test
    void everyNodeCarriesItsLine() {
        List<AvelShaderProblem> problems = new ArrayList<>();
        AvelShaderSyntax.File file = AvelShaderParser.parse("dir/test.avsl", "\n\nfloat f(float x) {\n    return\n        x * 2.0;\n}\n", problems);
        AvelShaderSyntax.Function function = (AvelShaderSyntax.Function) file.declarations().get(0);
        AvelShaderSyntax.Return statement = (AvelShaderSyntax.Return) function.body().statements().get(0);
        assertEquals(new AvelShaderLocation("dir/test.avsl", 3), function.location());
        assertEquals(4, statement.location().line());
        assertEquals(5, statement.value().location().line());
    }

    private static String render(Expression expression) {
        if (expression instanceof AvelShaderSyntax.Literal literal) return literal.text();
        if (expression instanceof AvelShaderSyntax.Name name) return name.name();
        if (expression instanceof AvelShaderSyntax.Member member) return "(" + render(member.base()) + "." + member.name() + ")";
        if (expression instanceof AvelShaderSyntax.Index index) return "(" + render(index.base()) + ")[" + (index.index() == null ? "" : render(index.index())) + "]";
        if (expression instanceof AvelShaderSyntax.Call call) {
            List<String> arguments = new ArrayList<>();
            for (Expression argument : call.arguments()) arguments.add(render(argument));
            String callee = call.callee() instanceof AvelShaderSyntax.Index index && index.index() == null ? render(index.base()) + "[]" : render(call.callee());
            if (call.callee() instanceof AvelShaderSyntax.Member member) callee = "(" + render(member.base()) + ")." + member.name();
            return callee + "(" + String.join(", ", arguments) + ")";
        }
        if (expression instanceof AvelShaderSyntax.Unary unary) {
            String operand = render(unary.operand());
            return unary.operator().isPostfix() ? "(" + operand + unary.operator().symbol + ")" : "(" + unary.operator().symbol + operand + ")";
        }
        if (expression instanceof AvelShaderSyntax.Binary binary) return "(" + render(binary.left()) + " " + binary.operator().symbol + " " + render(binary.right()) + ")";
        if (expression instanceof AvelShaderSyntax.Assign assign) return "(" + render(assign.target()) + " " + (assign.operator() == null ? "" : assign.operator().symbol) + "= " + render(assign.value()) + ")";
        AvelShaderSyntax.Conditional conditional = (AvelShaderSyntax.Conditional) expression;
        return "(" + render(conditional.condition()) + " ? " + render(conditional.whenTrue()) + " : " + render(conditional.whenFalse()) + ")";
    }
}

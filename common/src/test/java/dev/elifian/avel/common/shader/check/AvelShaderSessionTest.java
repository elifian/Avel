package dev.elifian.avel.common.shader.check;

import static dev.elifian.avel.common.shader.check.AvelShaderTesting.describe;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AvelShaderSessionTest {
    private static final String LIBRARY = """
            const float SCALE = 2.0;
            float scaled(float x) { return x * SCALE; }
            """;

    @Test
    void changedFunctionBodyRechecksOnlyItsModule() {
        AvelShaderTesting modules = new AvelShaderTesting()
                .file("lib/math.avsl", LIBRARY)
                .file("main.avsl", "import \"lib/math.avsl\";\nfloat use() { return scaled(1.0); }\n");
        AvelShaderSession.Result first = modules.check("main.avsl");
        assertTrue(first.isClean(), () -> describe(first.problems()).toString());
        assertEquals(Set.of("lib/math.avsl", "main.avsl"), first.checked());

        modules.file("lib/math.avsl", LIBRARY.replace("x * SCALE", "SCALE * x + 0.0"));
        AvelShaderSession.Result second = modules.check("main.avsl");
        assertEquals(Set.of("lib/math.avsl"), second.checked());
        assertEquals(first.exports().get("lib/math.avsl").hash(), second.exports().get("lib/math.avsl").hash());
        assertNotEquals(first.modules().get("lib/math.avsl").hash(), second.modules().get("lib/math.avsl").hash());

        assertEquals(Set.of(), modules.check("main.avsl").checked());
    }

    @Test
    void changedSignatureRechecksImporters() {
        AvelShaderTesting modules = new AvelShaderTesting()
                .file("lib/math.avsl", LIBRARY)
                .file("main.avsl", "import \"lib/math.avsl\";\nfloat use() { return scaled(1.0); }\n");
        modules.check("main.avsl");
        modules.file("lib/math.avsl", LIBRARY.replace("float scaled(float x)", "float scaled(float x, float y)"));
        AvelShaderSession.Result result = modules.check("main.avsl");
        assertEquals(Set.of("lib/math.avsl", "main.avsl"), result.checked());
        assertEquals(List.of("2: no overload of scaled takes (float); there are float scaled(float, float)"), describe(result.problems()));
    }

    @Test
    void importCycleIsReportedAtTheClosingImport() {
        AvelShaderSession.Result result = new AvelShaderTesting()
                .file("a.avsl", "import \"b.avsl\";\n")
                .file("b.avsl", "const int B = 1;\nimport \"/a.avsl\";\n")
                .check("a.avsl");
        assertEquals(1, result.problems().size());
        assertEquals("b.avsl", result.problems().get(0).location().file());
        assertEquals("2: import cycle: a.avsl -> b.avsl -> a.avsl", describe(result.problems()).get(0));
    }

    @Test
    void computedUniformHasOneOwnerInThePackAndNoNameOfTheHost() {
        AvelShaderSession.Result result = new AvelShaderTesting()
                .file("lib/sky.avsl", "uniform float gloom = 1.0;\n")
                .file("main.avsl", "import \"lib/sky.avsl\" as sky;\nuniform float gloom = 0.5;\nuniform float rainStrength = 0.0;\n")
                .check("main.avsl");
        assertEquals(List.of("2: uniform gloom is already declared in lib/sky.avsl", "3: uniform rainStrength has the name of a uniform of Avel; rename it"), describe(result.problems()));
    }

    @Test
    void importsAreNotTransitiveAndAliasesQualify() {
        AvelShaderSession.Result result = new AvelShaderTesting()
                .file("lib/base.avsl", "const float BASE = 1.0;\n")
                .file("lib/middle.avsl", "import \"base.avsl\";\nfloat middle() { return BASE; }\n")
                .file("main.avsl", "import \"lib/middle.avsl\" as m;\nfloat use() { return m.middle() + BASE; }\n")
                .check("main.avsl");
        assertEquals(List.of("2: unknown name BASE"), describe(result.problems()));
    }

    @Test
    void importPathsResolveFromTheImporterOrThePackRoot() {
        assertEquals("lib/sky.avsl", AvelShaderSession.resolve("lib/clouds.avsl", "sky.avsl"));
        assertEquals("lib/sky.avsl", AvelShaderSession.resolve("passes/fog.avsl", "/lib/sky.avsl"));
        assertEquals("lib/sky.avsl", AvelShaderSession.resolve("passes/fog.avsl", "../lib/./sky.avsl"));
    }

    @Test
    void importedPassesTakeThePositionOfTheirFirstImport() {
        String pass = "target colorTex : RGBA8 output;\n";
        AvelShaderSession.Result result = new AvelShaderTesting()
                .file("resources.avsl", pass)
                .file("passes/late.avsl", "import \"/resources.avsl\";\npass late { fragment { colorTex = vec4(1.0); } }\n")
                .file("main.avsl", "import \"resources.avsl\";\npass early { fragment { colorTex = vec4(0.0); } }\nimport \"passes/late.avsl\";\npass last { fragment { colorTex = vec4(0.5); } }\n")
                .check("main.avsl");
        assertTrue(result.isClean(), () -> describe(result.problems()).toString());
        assertEquals(List.of("early", "late", "last"), result.pipeline().stream().map(placed -> placed.pass().name()).toList());
    }

    @Test
    void exampleShaderPackChecksClean() {
        AvelShaderSession session = new AvelShaderSession(AvelShaderSessionTest::resource, List.of(new AvelShaderSession.ImplicitImport("@avel/prelude.avsl", null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel")));
        AvelShaderSession.Result result = session.check("pack.avsl");
        assertEquals(List.of(), describe(result.problems()));
        assertEquals(23, result.layers().size());
        assertEquals(Set.of(), session.check("pack.avsl").checked());
    }

    private static String resource(String path) {
        if (path.equals(AvelHostPrelude.PATH)) return AvelTestPrelude.text();
        String name = switch (path) {
            case "@avel/avel.avsl" -> "/assets/avel/avelsl/avel.avsl";
            default -> "/avelsl/pack/" + path;
        };
        try (InputStream stream = AvelShaderSessionTest.class.getResourceAsStream(name)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}

package dev.elifian.avel.common.avsl.compile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AvslSourceLinesTest {
    private static final String COMPILED = """
            #version 450 core
            uniform float exposure;
            #line 1
            #line 2 3 // avsl/composite/fog.fsh
            // avsl pack.avsl:4
            float fog(float d) {
                return d * density;
            }
            // avsl -
            buffer fogData { float density; };
            // avsl pack.avsl:10
            void main() {
                vec3 color = 1.0;
            #line 20 3 // avsl/composite/fog.fsh
                color += missing;
            }
            """;

    @Test
    void eachDriverFormatLeadsBackToTheAvslLine() {
        assertEquals("pack.avsl:11", AvslSourceLines.locate("compile failed (x / x fsh): 3:10(10): error: cannot convert", COMPILED));
        assertEquals("pack.avsl:5", AvslSourceLines.locate("compile failed (x / x fsh): 3(4) : error C1503: undefined variable \"density\"", COMPILED));
        assertEquals("pack.avsl:21", AvslSourceLines.locate("ERROR: 3:20: 'missing' : undeclared identifier", COMPILED));
        assertEquals("pack.avsl:21", AvslSourceLines.locate("Failed to compile fragment shader 'x fsh': x fsh:20: error: 'missing' : undeclared identifier", COMPILED));
    }

    @Test
    void generatedCodeHasNoAvslLine() {
        assertNull(AvslSourceLines.locate("0:2(1): error: exposure redeclared", COMPILED));
        assertNull(AvslSourceLines.locate("3:7(1): error: buffer block needs a binding", COMPILED));
        assertNull(AvslSourceLines.locate("program failed to link", COMPILED));
    }
}

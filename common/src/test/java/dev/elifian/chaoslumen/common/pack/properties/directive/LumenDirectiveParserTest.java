package dev.elifian.chaoslumen.common.pack.properties.directive;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class LumenDirectiveParserTest {
    @Test
    void mipmapBuffers() {
        String fragment = """
                const bool colortex12MipmapEnabled = true;
                const bool gaux1MipmapEnabled = true;
                const bool colortex3MipmapEnabled = false;
                /* const bool colortex0MipmapEnabled = true; */
                void main() {}
                """;

        assertArrayEquals(new int[] {4, 12}, LumenDirectiveParser.mipmappedBuffers(fragment));
    }

    @Test
    void mipmapNone() {
        assertNull(LumenDirectiveParser.mipmappedBuffers("const bool colortex1MipmapEnabled = false;\n"));
    }
}

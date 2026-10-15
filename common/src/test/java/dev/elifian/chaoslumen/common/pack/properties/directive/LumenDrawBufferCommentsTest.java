package dev.elifian.chaoslumen.common.pack.properties.directive;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class LumenDrawBufferCommentsTest {
    @Test
    void lineCommentOpener() {
        String fragment = """
                float maxR = viewPos.z;//*viewPos.z*mulfov2;
                /* RENDERTARGETS:3,14,12*/
                void main() {}
                """;

        assertArrayEquals(new int[] {3, 14, 12}, LumenDrawBufferComments.lastDeclaredDrawBuffers(fragment));
    }

    @Test
    void laterDirectiveWins() {
        String fragment = "/* RENDERTARGETS: 0,14 */\nvoid main() {}\n/* DRAWBUFFERS:73 */\n";

        assertArrayEquals(new int[] {7, 3}, LumenDrawBufferComments.lastDeclaredDrawBuffers(fragment));
    }
}

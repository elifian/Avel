package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.load.LumenTextCursor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class LumenDrawBufferComments {
    private static final String COMMENT_START = "/*";
    private static final String COMMENT_END = "*/";
    private static final String DRAW_BUFFERS_DIRECTIVE = "DRAWBUFFERS";
    private static final String RENDER_TARGETS_DIRECTIVE = "RENDERTARGETS";
    private static final char DIRECTIVE_BODY_START = ':';
    private static final String NO_DRAW_BUFFERS = "N";
    private static final String RENDER_TARGET_SEPARATOR = ",";
    private static final int DECIMAL_RADIX = 10;

    private LumenDrawBufferComments() {
    }

    static int[] lastDeclaredDrawBuffers(String text) {
        int[] drawBuffers = null;
        int commentStart = text.indexOf(COMMENT_START);
        while (commentStart >= 0) {
            int commentEnd = text.indexOf(COMMENT_END, commentStart + COMMENT_START.length());
            if (commentEnd < 0) {
                break;
            }
            LumenTextCursor cursor = new LumenTextCursor(text, commentStart + COMMENT_START.length());
            int[] declaredDrawBuffers = parseDirectiveComment(cursor, commentEnd);
            if (declaredDrawBuffers != null) {
                drawBuffers = declaredDrawBuffers;
            }
            commentStart = text.indexOf(COMMENT_START, commentEnd + COMMENT_END.length());
        }
        return drawBuffers;
    }

    private static int[] parseDirectiveComment(LumenTextCursor cursor, int commentEnd) {
        cursor.skipSpaces();
        boolean isDrawBuffers = cursor.consume(DRAW_BUFFERS_DIRECTIVE);
        if (!isDrawBuffers && !cursor.consume(RENDER_TARGETS_DIRECTIVE)) {
            return null;
        }
        String body = readDirectiveBody(cursor, commentEnd);
        if (body == null) {
            return null;
        }
        return isDrawBuffers ? parseDrawBuffers(body) : parseRenderTargets(body);
    }

    private static String readDirectiveBody(LumenTextCursor cursor, int commentEnd) {
        cursor.skipSpaces();
        if (cursor.position() >= commentEnd || !cursor.isAt(DIRECTIVE_BODY_START)) {
            return null;
        }
        return cursor.text().substring(cursor.position() + 1, commentEnd).trim();
    }

    private static int[] parseDrawBuffers(String body) {
        if (body.equals(NO_DRAW_BUFFERS)) {
            return new int[0];
        }
        int[] drawBuffers = new int[body.length()];
        int count = 0;
        for (int i = 0; i < body.length(); i++) {
            char character = body.charAt(i);
            if (isAsciiDigit(character)) {
                drawBuffers[count++] = Character.digit(character, DECIMAL_RADIX);
            } else if (!Character.isWhitespace(character)) {
                break;
            }
        }
        return Arrays.copyOf(drawBuffers, count);
    }

    private static boolean isAsciiDigit(char character) {
        return character >= '0' && character <= '9';
    }

    private static int[] parseRenderTargets(String body) {
        List<Integer> renderTargets = new ArrayList<>();
        for (String part : body.split(RENDER_TARGET_SEPARATOR)) {
            String target = part.trim();
            if (target.isEmpty()) {
                continue;
            }
            try {
                renderTargets.add(Integer.parseInt(target));
            } catch (NumberFormatException exception) {
                break;
            }
        }
        return renderTargets.stream().mapToInt(Integer::intValue).toArray();
    }
}

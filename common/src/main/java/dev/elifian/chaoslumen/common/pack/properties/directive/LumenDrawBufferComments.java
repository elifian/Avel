package dev.elifian.chaoslumen.common.pack.properties.directive;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class LumenDrawBufferComments {
    private static final String COMMENT_START = "/*";
    private static final String COMMENT_END = "*/";
    private static final String DRAW_BUFFERS_PREFIX = "DRAWBUFFERS:";
    private static final String RENDER_TARGETS_PREFIX = "RENDERTARGETS:";
    private static final String NO_DRAW_BUFFERS = "N";
    private static final String RENDER_TARGET_SEPARATOR = ",";
    private static final int DECIMAL_RADIX = 10;
    private static final int NOT_FOUND = -1;

    private LumenDrawBufferComments() {
    }

    static int[] lastDeclaredDrawBuffers(String text) {
        int drawBuffers = directiveStart(text, DRAW_BUFFERS_PREFIX);
        int renderTargets = directiveStart(text, RENDER_TARGETS_PREFIX);
        if (drawBuffers == NOT_FOUND && renderTargets == NOT_FOUND) {
            return null;
        }
        if (drawBuffers > renderTargets) {
            String body = directiveBody(text, drawBuffers + DRAW_BUFFERS_PREFIX.length());
            return body == null ? null : parseDrawBuffers(body);
        }
        String body = directiveBody(text, renderTargets + RENDER_TARGETS_PREFIX.length());
        return body == null ? null : parseRenderTargets(body);
    }

    private static int directiveStart(String text, String prefix) {
        int start = text.lastIndexOf(prefix);
        if (start == NOT_FOUND) {
            return NOT_FOUND;
        }
        int end = start;
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return text.startsWith(COMMENT_START, end - COMMENT_START.length()) ? start : NOT_FOUND;
    }

    private static String directiveBody(String text, int bodyStart) {
        int bodyEnd = text.indexOf(COMMENT_END, bodyStart);
        return bodyEnd == NOT_FOUND ? null : text.substring(bodyStart, bodyEnd).trim();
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

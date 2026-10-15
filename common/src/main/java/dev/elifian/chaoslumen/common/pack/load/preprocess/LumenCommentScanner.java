package dev.elifian.chaoslumen.common.pack.load.preprocess;

final class LumenCommentScanner {
    static final int NOT_FOUND = -1;

    private static final char SLASH = '/';
    private static final char STAR = '*';
    private static final char BLOCK_COMMENT_REPLACEMENT = ' ';
    private static final String BLOCK_COMMENT_OPENING = "/*";
    private static final String BLOCK_COMMENT_CLOSING = "*/";

    private LumenCommentScanner() {
    }

    static int findCommentStart(String line, int from) {
        for (int i = from; i + 1 < line.length(); i++) {
            if (line.charAt(i) == SLASH && isCommentIntroducer(line.charAt(i + 1))) {
                return i;
            }
        }
        return NOT_FOUND;
    }

    static int codeEnd(String line) {
        int commentStart = findCommentStart(line, 0);
        return commentStart == NOT_FOUND ? line.length() : commentStart;
    }

    static boolean isLineCommentAt(String line, int commentStart) {
        return line.charAt(commentStart + 1) == SLASH;
    }

    static boolean isBlockCommentAt(String line, int index) {
        return line.startsWith(BLOCK_COMMENT_OPENING, index);
    }

    static int findEndOfOpenedBlockComment(String line, int commentStart) {
        return findBlockCommentEnd(line, commentStart + BLOCK_COMMENT_OPENING.length());
    }

    static int findBlockCommentEnd(String line, int searchFrom) {
        int closingStart = line.indexOf(BLOCK_COMMENT_CLOSING, searchFrom);
        return closingStart < 0 ? NOT_FOUND : closingStart + BLOCK_COMMENT_CLOSING.length();
    }

    static boolean endsInsideBlockComment(String line, int from) {
        int position = from;
        while (true) {
            int commentStart = findCommentStart(line, position);
            if (commentStart == NOT_FOUND || isLineCommentAt(line, commentStart)) {
                return false;
            }
            int commentEnd = findEndOfOpenedBlockComment(line, commentStart);
            if (commentEnd == NOT_FOUND) {
                return true;
            }
            position = commentEnd;
        }
    }

    static LumenScannedLine stripComments(String line, int from) {
        StringBuilder withoutBlockComments = null;
        int segmentStart = from;
        while (true) {
            int commentStart = findCommentStart(line, segmentStart);
            if (commentStart == NOT_FOUND) {
                return closedLine(finishSegment(withoutBlockComments, line, segmentStart, line.length()));
            }
            if (isLineCommentAt(line, commentStart)) {
                return closedLine(finishSegment(withoutBlockComments, line, segmentStart, commentStart));
            }
            if (withoutBlockComments == null) {
                withoutBlockComments = new StringBuilder(line.length());
            }
            withoutBlockComments.append(line, segmentStart, commentStart).append(BLOCK_COMMENT_REPLACEMENT);
            int commentEnd = findEndOfOpenedBlockComment(line, commentStart);
            if (commentEnd == NOT_FOUND) {
                return new LumenScannedLine(withoutBlockComments.toString(), true);
            }
            segmentStart = commentEnd;
        }
    }

    private static boolean isCommentIntroducer(char character) {
        return character == SLASH || character == STAR;
    }

    private static String finishSegment(StringBuilder builder, String line, int start, int end) {
        return builder == null ? line.substring(start, end) : builder.append(line, start, end).toString();
    }

    private static LumenScannedLine closedLine(String text) {
        return new LumenScannedLine(text, false);
    }
}

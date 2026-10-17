package dev.elifian.avel.common.pack.load.preprocess;

import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable;
import java.util.List;

final class AvelCodeMacroExpander {
    private static final int EXPANSION_HEADROOM = 32;

    private final AvelMacroTable macros;

    AvelCodeMacroExpander(AvelMacroTable macros) {
        this.macros = macros;
    }

    AvelScannedLine expandCodeSegments(String line, int from) {
        StringBuilder expanded = null;
        int segmentStart = from;
        while (true) {
            int commentStart = AvelCommentScanner.findCommentStart(line, segmentStart);
            int segmentEnd = commentStart == AvelCommentScanner.NOT_FOUND ? line.length() : commentStart;
            expanded = appendCodeSegment(expanded, line, from, segmentStart, segmentEnd);
            boolean isRestOfLineComment = commentStart == AvelCommentScanner.NOT_FOUND
                    || AvelCommentScanner.isLineCommentAt(line, commentStart);
            if (isRestOfLineComment) {
                appendIfExpanding(expanded, line, segmentEnd, line.length());
                return new AvelScannedLine(finish(expanded, line, from), false);
            }
            int commentEnd = AvelCommentScanner.findEndOfOpenedBlockComment(line, commentStart);
            if (commentEnd == AvelCommentScanner.NOT_FOUND) {
                appendIfExpanding(expanded, line, commentStart, line.length());
                return new AvelScannedLine(finish(expanded, line, from), true);
            }
            appendIfExpanding(expanded, line, commentStart, commentEnd);
            segmentStart = commentEnd;
        }
    }

    private StringBuilder appendCodeSegment(StringBuilder expanded, String line, int from, int segmentStart,
            int segmentEnd) {
        if (!this.macros.containsMacro(line, segmentStart, segmentEnd)) {
            appendIfExpanding(expanded, line, segmentStart, segmentEnd);
            return expanded;
        }
        StringBuilder output = expanded != null ? expanded : startExpansion(line, from, segmentStart);
        appendExpandedTokens(output, line, segmentStart, segmentEnd);
        return output;
    }

    private static StringBuilder startExpansion(String line, int from, int firstExpandedSegment) {
        StringBuilder output = new StringBuilder(line.length() + EXPANSION_HEADROOM);
        return output.append(line, from, firstExpandedSegment);
    }

    private void appendExpandedTokens(StringBuilder output, String line, int segmentStart, int segmentEnd) {
        List<Token> tokens = AvelMacroTable.tokenize(line, segmentStart, segmentEnd);
        int firstTokenStart = tokens.isEmpty() ? segmentEnd : tokens.get(0).start;
        int lastTokenEnd = tokens.isEmpty() ? segmentEnd : tokens.get(tokens.size() - 1).end();
        output.append(line, segmentStart, firstTokenStart);
        output.append(AvelMacroTable.render(this.macros.expand(tokens), line));
        output.append(line, lastTokenEnd, segmentEnd);
    }

    private static void appendIfExpanding(StringBuilder expanded, String line, int start, int end) {
        if (expanded != null) {
            expanded.append(line, start, end);
        }
    }

    private static String finish(StringBuilder expanded, String line, int from) {
        return expanded == null ? line.substring(from) : expanded.toString();
    }
}

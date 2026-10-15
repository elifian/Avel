package dev.elifian.chaoslumen.common.pack.load.preprocess;

import java.util.List;

public final class LumenLogicalLineReader {
    private static final String LINE_CONTINUATION = "\\";
    private static final char JOINED_LINE_SEPARATOR = ' ';

    private final List<String> physicalLines;
    private int nextPhysicalIndex;
    private String text;
    private int lineNumber;
    private int physicalLineCount;

    public LumenLogicalLineReader(List<String> physicalLines) {
        this.physicalLines = physicalLines;
    }

    boolean hasNextLine() {
        return this.nextPhysicalIndex < this.physicalLines.size();
    }

    void readNextLine() {
        this.lineNumber = this.nextPhysicalIndex + 1;
        this.text = this.physicalLines.get(this.nextPhysicalIndex++);
        this.physicalLineCount = 1;
        joinContinuationLines();
    }

    boolean isNextLineDirective() {
        return LumenDirectiveLine.isDirective(this.physicalLines.get(this.nextPhysicalIndex));
    }

    void appendNextLine(int keptLength) {
        this.text = this.text.substring(0, keptLength) + JOINED_LINE_SEPARATOR
                + this.physicalLines.get(this.nextPhysicalIndex++);
        this.physicalLineCount++;
        joinContinuationLines();
    }

    String text() {
        return this.text;
    }

    int lineNumber() {
        return this.lineNumber;
    }

    int physicalLineCount() {
        return this.physicalLineCount;
    }

    int totalPhysicalLines() {
        return this.physicalLines.size();
    }

    private void joinContinuationLines() {
        String lastPhysicalLine = this.physicalLines.get(this.nextPhysicalIndex - 1);
        while (lastPhysicalLine.endsWith(LINE_CONTINUATION) && hasNextLine()) {
            lastPhysicalLine = this.physicalLines.get(this.nextPhysicalIndex++);
            this.text = this.text.substring(0, this.text.length() - LINE_CONTINUATION.length()) + lastPhysicalLine;
            this.physicalLineCount++;
        }
    }
}

package dev.elifian.chaoslumen.common.pack.load.preprocess;

import dev.elifian.chaoslumen.common.pack.load.include.LumenIncludePaths;
import dev.elifian.chaoslumen.common.pack.load.include.LumenLineFileIndex;
import java.util.LinkedHashSet;
import java.util.Set;

final class LumenStageOutput {
    private static final int INITIAL_CAPACITY = 64 * 1024;
    private static final String NEWLINE = "\n";
    private static final String LINE_MARKER = "#line ";
    private static final String FILE_NAME_COMMENT = " // ";
    private static final String VERSION_DIRECTIVE = "#version";
    private static final int NO_FILE = -1;
    private static final int UNSYNCHRONIZED_LINE = 0;
    private static final int SINGLE_PHYSICAL_LINE = 1;

    private final LumenLineFileIndex lineFileIndex;
    private final StringBuilder text = new StringBuilder(INITIAL_CAPACITY);
    private final Set<String> hoistedExtensions = new LinkedHashSet<>();
    private int previousFileIndex = NO_FILE;
    private int expectedLineNumber = UNSYNCHRONIZED_LINE;
    private VersionDirective version;

    LumenStageOutput(LumenLineFileIndex lineFileIndex) {
        this.lineFileIndex = lineFileIndex;
    }

    void appendLine(String line, int fileIndex, int lineNumber, int physicalLineCount) {
        if (!continuesPreviousLine(fileIndex, lineNumber) && !isLeadingVersion(line)) {
            appendLineMarker(this.text, lineNumber, fileIndex);
        }
        this.text.append(line).append(NEWLINE);
        this.previousFileIndex = fileIndex;
        boolean isJoinedLine = physicalLineCount != SINGLE_PHYSICAL_LINE;
        this.expectedLineNumber = isJoinedLine ? UNSYNCHRONIZED_LINE : lineNumber + 1;
    }

    void appendLineDirective(String line, int fileIndex, int lineNumber, int physicalLineCount) {
        appendLine(line, fileIndex, lineNumber, physicalLineCount);
        this.expectedLineNumber = UNSYNCHRONIZED_LINE;
    }

    boolean hasVersion() {
        return this.version != null;
    }

    void appendVersion(String line, int fileIndex, int lineNumber, int physicalLineCount) {
        int lastPhysicalLine = lineNumber + physicalLineCount - 1;
        this.version = new VersionDirective(fileIndex, lastPhysicalLine);
        appendLine(line, fileIndex, lineNumber, physicalLineCount);
    }

    void hoistExtension(String extensionLine) {
        this.hoistedExtensions.add(extensionLine);
    }

    String finish() {
        if (this.hoistedExtensions.isEmpty()) {
            return this.text.toString();
        }
        StringBuilder hoisted = extensionLines();
        if (!hasVersion()) {
            return hoisted.append(this.text).toString();
        }
        int afterVersionLine = this.text.indexOf(NEWLINE) + NEWLINE.length();
        if (!hasLineMarkerAt(afterVersionLine)) {
            appendLineMarker(hoisted, this.version.lastPhysicalLine() + 1, this.version.fileIndex());
        }
        return this.text.insert(afterVersionLine, hoisted).toString();
    }

    private boolean continuesPreviousLine(int fileIndex, int lineNumber) {
        return fileIndex == this.previousFileIndex && lineNumber == this.expectedLineNumber;
    }

    private boolean isLeadingVersion(String line) {
        return this.text.isEmpty() && line.startsWith(VERSION_DIRECTIVE);
    }

    private void appendLineMarker(StringBuilder target, int lineNumber, int fileIndex) {
        String displayName = LumenIncludePaths.displayName(this.lineFileIndex.pathOf(fileIndex));
        target.append(LINE_MARKER).append(lineNumber).append(' ').append(fileIndex)
                .append(FILE_NAME_COMMENT).append(displayName).append(NEWLINE);
    }

    private StringBuilder extensionLines() {
        StringBuilder lines = new StringBuilder();
        for (String extension : this.hoistedExtensions) {
            lines.append(extension).append(NEWLINE);
        }
        return lines;
    }

    private boolean hasLineMarkerAt(int offset) {
        int markerEnd = Math.min(offset + LINE_MARKER.length(), this.text.length());
        return LINE_MARKER.contentEquals(this.text.subSequence(offset, markerEnd));
    }

    private record VersionDirective(int fileIndex, int lastPhysicalLine) {
    }
}

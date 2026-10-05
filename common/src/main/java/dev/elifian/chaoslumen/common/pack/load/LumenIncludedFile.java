package dev.elifian.chaoslumen.common.pack.load;

import java.util.List;

final class LumenIncludedFile {
    private final String path;
    private final int lineFileIndex;
    private final LumenLogicalLineReader lines;
    private final LumenConditionalStack conditionals = new LumenConditionalStack();
    private boolean isInsideBlockComment;

    LumenIncludedFile(String path, int lineFileIndex, List<String> physicalLines) {
        this.path = path;
        this.lineFileIndex = lineFileIndex;
        this.lines = new LumenLogicalLineReader(physicalLines);
    }

    String path() {
        return this.path;
    }

    int lineFileIndex() {
        return this.lineFileIndex;
    }

    LumenLogicalLineReader lines() {
        return this.lines;
    }

    LumenConditionalStack conditionals() {
        return this.conditionals;
    }

    boolean isActive() {
        return this.conditionals.isActive();
    }

    boolean isInsideBlockComment() {
        return this.isInsideBlockComment;
    }

    void setInsideBlockComment(boolean isInsideBlockComment) {
        this.isInsideBlockComment = isInsideBlockComment;
    }
}

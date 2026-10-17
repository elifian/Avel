package dev.elifian.avel.common.pack.load.include;

import dev.elifian.avel.common.pack.load.preprocess.AvelConditionalStack;
import dev.elifian.avel.common.pack.load.preprocess.AvelLogicalLineReader;
import java.util.List;

public final class AvelIncludedFile {
    private final String path;
    private final int lineFileIndex;
    private final AvelLogicalLineReader lines;
    private final AvelConditionalStack conditionals = new AvelConditionalStack();
    private boolean isInsideBlockComment;

    public AvelIncludedFile(String path, int lineFileIndex, List<String> physicalLines) {
        this.path = path;
        this.lineFileIndex = lineFileIndex;
        this.lines = new AvelLogicalLineReader(physicalLines);
    }

    public String path() {
        return this.path;
    }

    public int lineFileIndex() {
        return this.lineFileIndex;
    }

    public AvelLogicalLineReader lines() {
        return this.lines;
    }

    public AvelConditionalStack conditionals() {
        return this.conditionals;
    }

    public boolean isActive() {
        return this.conditionals.isActive();
    }

    public boolean isInsideBlockComment() {
        return this.isInsideBlockComment;
    }

    public void setInsideBlockComment(boolean isInsideBlockComment) {
        this.isInsideBlockComment = isInsideBlockComment;
    }
}

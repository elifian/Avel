package dev.elifian.chaoslumen.common.pack.load.include;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenConditionalStack;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenLogicalLineReader;
import java.util.List;

public final class LumenIncludedFile {
    private final String path;
    private final int lineFileIndex;
    private final LumenLogicalLineReader lines;
    private final LumenConditionalStack conditionals = new LumenConditionalStack();
    private boolean isInsideBlockComment;

    public LumenIncludedFile(String path, int lineFileIndex, List<String> physicalLines) {
        this.path = path;
        this.lineFileIndex = lineFileIndex;
        this.lines = new LumenLogicalLineReader(physicalLines);
    }

    public String path() {
        return this.path;
    }

    public int lineFileIndex() {
        return this.lineFileIndex;
    }

    public LumenLogicalLineReader lines() {
        return this.lines;
    }

    public LumenConditionalStack conditionals() {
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

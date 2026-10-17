package dev.elifian.avel.common.pack.load.preprocess;

import java.util.ArrayList;
import java.util.List;

public final class AvelConditionalStack {
    private final List<AvelConditionalBlock> openBlocks = new ArrayList<>();

    public boolean isActive() {
        return isEmpty() || innermost().isActive();
    }

    public boolean isEmpty() {
        return this.openBlocks.isEmpty();
    }

    public int depth() {
        return this.openBlocks.size();
    }

    public AvelConditionalBlock innermost() {
        return this.openBlocks.get(this.openBlocks.size() - 1);
    }

    public void open(boolean isParentActive, boolean isActive) {
        this.openBlocks.add(new AvelConditionalBlock(isParentActive, isActive));
    }

    public void closeInnermost() {
        this.openBlocks.remove(this.openBlocks.size() - 1);
    }
}

package dev.elifian.chaoslumen.common.pack.load.preprocess;

public final class LumenConditionalBlock {
    private final boolean isParentActive;
    private boolean isActive;
    private boolean hasTakenBranch;
    private boolean hasSeenElse;

    LumenConditionalBlock(boolean isParentActive, boolean isActive) {
        this.isParentActive = isParentActive;
        this.isActive = isActive;
        this.hasTakenBranch = isActive;
    }

    public boolean isActive() {
        return this.isActive;
    }

    public boolean hasSeenElse() {
        return this.hasSeenElse;
    }

    public boolean canTakeAnotherBranch() {
        return this.isParentActive && !this.hasTakenBranch;
    }

    public void enterElifBranch(boolean isConditionTrue) {
        this.isActive = isConditionTrue;
        this.hasTakenBranch = isConditionTrue;
    }

    public void skipElifBranch() {
        this.isActive = false;
    }

    public void enterElseBranch() {
        this.hasSeenElse = true;
        this.isActive = canTakeAnotherBranch();
        this.hasTakenBranch = true;
    }
}

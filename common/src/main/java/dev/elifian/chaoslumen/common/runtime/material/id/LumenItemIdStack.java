package dev.elifian.chaoslumen.common.runtime.material.id;

final class LumenItemIdStack {
    private static final int MAX_SAVED_LEVELS = 16;

    private final LumenDrawIds[] savedLevels = createSavedLevels();
    private int depth;

    void push(LumenDrawIds current) {
        if (this.depth < MAX_SAVED_LEVELS) {
            this.savedLevels[this.depth].copyFrom(current);
        }
        this.depth++;
    }

    void popInto(LumenDrawIds current) {
        if (this.depth == 0) {
            return;
        }
        this.depth--;
        if (this.depth < MAX_SAVED_LEVELS) {
            current.restoreItemIdsFrom(this.savedLevels[this.depth]);
        }
    }

    void clear() {
        this.depth = 0;
    }

    private static LumenDrawIds[] createSavedLevels() {
        LumenDrawIds[] levels = new LumenDrawIds[MAX_SAVED_LEVELS];
        for (int i = 0; i < levels.length; i++) {
            levels[i] = new LumenDrawIds();
        }
        return levels;
    }
}

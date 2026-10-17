package dev.elifian.avel.common.runtime.material.id;

final class AvelItemIdStack {
    private static final int MAX_SAVED_LEVELS = 16;

    private final AvelDrawIds[] savedLevels = createSavedLevels();
    private int depth;

    void push(AvelDrawIds current) {
        if (this.depth < MAX_SAVED_LEVELS) {
            this.savedLevels[this.depth].copyFrom(current);
        }
        this.depth++;
    }

    void popInto(AvelDrawIds current) {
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

    private static AvelDrawIds[] createSavedLevels() {
        AvelDrawIds[] levels = new AvelDrawIds[MAX_SAVED_LEVELS];
        for (int i = 0; i < levels.length; i++) {
            levels[i] = new AvelDrawIds();
        }
        return levels;
    }
}

package dev.elifian.chaoslumen.common.profiler;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

public final class LumenProfileScopes {
    private static final int UNSEEN_PARENT = -2;
    private final Map<LumenProfileKind, Object2IntOpenHashMap<String>> idsByKind =
            new EnumMap<>(LumenProfileKind.class);
    private final LumenProfileLabel[] labels;
    private final LumenProfileKind[] kinds;
    private final int[] parents;
    private int count;

    LumenProfileScopes(int capacity) {
        this.labels = new LumenProfileLabel[capacity];
        this.kinds = new LumenProfileKind[capacity];
        this.parents = new int[capacity];
        Arrays.fill(this.parents, UNSEEN_PARENT);
        for (LumenProfileKind kind : LumenProfileKind.values()) {
            Object2IntOpenHashMap<String> ids = new Object2IntOpenHashMap<>();
            ids.defaultReturnValue(LumenProfiler.NO_SCOPE);
            this.idsByKind.put(kind, ids);
        }
    }

    int id(LumenProfileKind kind, String name) {
        Object2IntOpenHashMap<String> ids = this.idsByKind.get(kind);
        int id = ids.getInt(name);
        if (id != LumenProfiler.NO_SCOPE || this.count == this.kinds.length) {
            return id;
        }
        id = this.count++;
        this.labels[id] = kind.label(name);
        this.kinds[id] = kind;
        ids.put(name, id);
        return id;
    }

    public int count() {
        return this.count;
    }

    public LumenProfileLabel label(int scope) {
        return this.labels[scope];
    }

    public LumenProfileKind kind(int scope) {
        return this.kinds[scope];
    }

    public int parent(int scope) {
        int parent = this.parents[scope];
        return parent == UNSEEN_PARENT ? LumenProfiler.NO_SCOPE : parent;
    }

    void observeParent(int scope, int parent) {
        int known = this.parents[scope];
        if (known == parent || known == LumenProfiler.NO_SCOPE) {
            return;
        }
        boolean isConsistent = known == UNSEEN_PARENT && !isAncestor(scope, parent);
        this.parents[scope] = isConsistent ? parent : LumenProfiler.NO_SCOPE;
    }

    private boolean isAncestor(int scope, int descendant) {
        for (int current = descendant; current >= 0; current = this.parents[current]) {
            if (current == scope) {
                return true;
            }
        }
        return false;
    }

    public boolean isGpuTimed(int scope) {
        return this.kinds[scope].isGpuTimed();
    }
}

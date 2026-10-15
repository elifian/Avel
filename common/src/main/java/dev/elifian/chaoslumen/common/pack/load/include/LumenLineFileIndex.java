package dev.elifian.chaoslumen.common.pack.load.include;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LumenLineFileIndex {
    private final Map<String, Integer> indicesByPath = new HashMap<>();
    private final List<String> pathsByIndex = new ArrayList<>();

    public int indexOf(String path) {
        Integer existingIndex = this.indicesByPath.get(path);
        if (existingIndex != null) {
            return existingIndex;
        }
        int newIndex = this.pathsByIndex.size();
        this.indicesByPath.put(path, newIndex);
        this.pathsByIndex.add(path);
        return newIndex;
    }

    public String pathOf(int index) {
        return this.pathsByIndex.get(index);
    }

    List<String> paths() {
        return Collections.unmodifiableList(this.pathsByIndex);
    }
}

package dev.elifian.chaoslumen.common.pack.material;

import java.util.List;
import java.util.Map;

public record LumenMaterials(Map<Integer, List<String>> blocks, Map<Integer, List<String>> items,
        Map<Integer, List<String>> entities, Map<String, List<String>> layers) {
    public static final LumenMaterials EMPTY = new LumenMaterials(Map.of(), Map.of(), Map.of(), Map.of());
}

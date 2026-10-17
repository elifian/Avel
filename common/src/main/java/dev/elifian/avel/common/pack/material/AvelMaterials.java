package dev.elifian.avel.common.pack.material;

import java.util.List;
import java.util.Map;

public record AvelMaterials(Map<Integer, List<String>> blocks, Map<Integer, List<String>> items,
        Map<Integer, List<String>> entities, Map<String, List<String>> layers) {
    public static final AvelMaterials EMPTY = new AvelMaterials(Map.of(), Map.of(), Map.of(), Map.of());
}

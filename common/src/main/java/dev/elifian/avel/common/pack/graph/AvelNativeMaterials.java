package dev.elifian.avel.common.pack.graph;

import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.shader.check.AvelShaderMaterials;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Material;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.MaterialKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The material mapping of a native pack, in the token format of an Iris pack's {@code block.properties}. */
public final class AvelNativeMaterials {
    private static final String TAG_MARK = "%";
    private static final char PART_SEPARATOR = ':';

    private AvelNativeMaterials() {
    }

    public static AvelMaterials of(List<AvelShaderModule> modules) {
        Map<SymbolId, Integer> ids = AvelShaderMaterials.ids(modules);
        Map<MaterialKind, Map<Integer, List<String>>> byKind = new EnumMap<>(MaterialKind.class);
        for (MaterialKind kind : MaterialKind.values()) byKind.put(kind, new LinkedHashMap<>());
        for (AvelShaderModule module : modules) {
            for (Material material : module.materials()) {
                List<String> tokens = new ArrayList<>();
                for (String id : material.ids()) tokens.add(token(AvelShaderMaterials.parse(id)));
                byKind.get(material.kind()).put(ids.get(material.id()), List.copyOf(tokens));
            }
        }
        return new AvelMaterials(Map.copyOf(byKind.get(MaterialKind.BLOCKS)), Map.copyOf(byKind.get(MaterialKind.ITEMS)), Map.copyOf(byKind.get(MaterialKind.ENTITIES)), Map.of());
    }

    /** {@code #minecraft:logs[axis=y|x]} becomes {@code %minecraft:logs:axis=y,x}. */
    private static String token(AvelShaderMaterials.Entry entry) {
        StringBuilder token = new StringBuilder(entry.isTag() ? TAG_MARK : "").append(entry.name());
        for (Map.Entry<String, Set<String>> property : entry.properties().entrySet()) token.append(PART_SEPARATOR).append(property.getKey()).append('=').append(String.join(",", property.getValue()));
        return token.toString();
    }
}

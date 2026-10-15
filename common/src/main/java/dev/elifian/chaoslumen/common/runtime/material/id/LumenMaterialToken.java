package dev.elifian.chaoslumen.common.runtime.material.id;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

record LumenMaterialToken(ResourceLocation id, boolean isTag, List<LumenStateFilter> filters) {
    private static final String TAG_PREFIX = "%";
    private static final String DEFAULT_NAMESPACE = "minecraft";
    private static final String PART_SEPARATOR = ":";
    private static final char PROPERTY_VALUE_SEPARATOR = '=';
    private static final String ALTERNATIVE_VALUE_SEPARATOR = ",";
    private static final int FIRST_FILTER_WITH_NAMESPACE = 2;
    private static final int FIRST_FILTER_WITHOUT_NAMESPACE = 1;
    private static final LumenMaterialToken UNUSABLE = null;

    static LumenMaterialToken parse(String token) {
        boolean isTag = token.startsWith(TAG_PREFIX);
        String body = isTag ? token.substring(TAG_PREFIX.length()) : token;
        String[] parts = body.split(PART_SEPARATOR);
        if (parts.length == 0 || parts[0].isEmpty()) {
            return UNUSABLE;
        }
        boolean hasNamespace = hasExplicitNamespace(parts);
        String path = hasNamespace ? parts[1] : parts[0];
        if (isLegacyNumericIdOrEmpty(path)) {
            return UNUSABLE;
        }
        String namespace = hasNamespace ? parts[0] : DEFAULT_NAMESPACE;
        ResourceLocation id = ResourceLocation.tryParse(namespace + PART_SEPARATOR + path);
        if (id == null) {
            return UNUSABLE;
        }
        int firstFilter = hasNamespace ? FIRST_FILTER_WITH_NAMESPACE : FIRST_FILTER_WITHOUT_NAMESPACE;
        List<LumenStateFilter> filters = parseFilters(parts, firstFilter);
        return filters == null ? UNUSABLE : new LumenMaterialToken(id, isTag, filters);
    }

    private static boolean hasExplicitNamespace(String[] parts) {
        return parts.length >= 2 && parts[1].indexOf(PROPERTY_VALUE_SEPARATOR) < 0;
    }

    private static boolean isLegacyNumericIdOrEmpty(String path) {
        for (int i = 0; i < path.length(); i++) {
            if (!Character.isDigit(path.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static List<LumenStateFilter> parseFilters(String[] parts, int firstFilter) {
        Map<String, Set<String>> valuesByProperty = new LinkedHashMap<>();
        for (int i = firstFilter; i < parts.length; i++) {
            int separatorIndex = parts[i].indexOf(PROPERTY_VALUE_SEPARATOR);
            boolean hasPropertyName = separatorIndex > 0;
            if (!hasPropertyName) {
                return null;
            }
            String property = parts[i].substring(0, separatorIndex);
            String alternatives = parts[i].substring(separatorIndex + 1);
            valuesByProperty.put(property, Set.copyOf(List.of(alternatives.split(ALTERNATIVE_VALUE_SEPARATOR))));
        }
        return valuesByProperty.entrySet().stream()
                .map(entry -> new LumenStateFilter(entry.getKey(), entry.getValue()))
                .toList();
    }
}

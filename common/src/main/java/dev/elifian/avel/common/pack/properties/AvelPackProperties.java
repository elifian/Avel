package dev.elifian.avel.common.pack.properties;

import dev.elifian.avel.common.pack.properties.macro.AvelLiterals;
import java.util.List;
import java.util.Map;

public record AvelPackProperties(Map<String, String> flags, Map<String, String> programToggles,
        Map<String, String> textures, List<AvelExpressionBinding> customUniforms,
        List<AvelExpressionBinding> variables, Map<String, String> renderTargets, List<String> sliders,
        Map<String, Map<String, String>> profiles, Map<String, List<String>> screens,
        Map<String, Integer> screenColumns,
        Map<String, List<String>> dimensions, Map<String, String> raw) {

    public record AvelExpressionBinding(String type, String name, String expression) {
    }

    public boolean flag(String key, boolean fallback) {
        String value = this.flags.get(key);
        return value == null ? fallback : AvelLiterals.isTrue(value);
    }
}

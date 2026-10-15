package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.List;
import java.util.Map;

public record LumenPackProperties(Map<String, String> flags, Map<String, String> programToggles,
        Map<String, String> textures, List<LumenExpressionBinding> customUniforms,
        List<LumenExpressionBinding> variables, Map<String, String> renderTargets, List<String> sliders,
        Map<String, Map<String, String>> profiles, Map<String, List<String>> screens,
        Map<String, Integer> screenColumns,
        Map<String, List<String>> dimensions, Map<String, String> raw) {

    public record LumenExpressionBinding(String type, String name, String expression) {
    }

    public boolean flag(String key, boolean fallback) {
        String value = this.flags.get(key);
        return value == null ? fallback : LumenLiterals.isTrue(value);
    }
}

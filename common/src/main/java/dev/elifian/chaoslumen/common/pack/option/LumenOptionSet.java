package dev.elifian.chaoslumen.common.pack.option;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record LumenOptionSet(Map<String, LumenOption> options, Map<String, String> values, String profile) {

    public enum Kind {
        TOGGLE,
        DEFINE,
        CONSTANT
    }

    public record LumenOption(String name, Kind kind, String type, String defaultValue, List<String> allowed,
            String sourcePath) {
        private static final String BOOLEAN_TYPE = "bool";
        private static final Set<String> BOOLEAN_LITERALS = Set.of("true", "false");

        public boolean isBoolean() {
            return this.kind == Kind.TOGGLE || BOOLEAN_TYPE.equals(this.type);
        }

        public boolean accepts(String value) {
            if (isBoolean()) {
                return BOOLEAN_LITERALS.contains(value);
            }
            return this.allowed.isEmpty() || this.allowed.contains(value);
        }
    }

    public String value(String name) {
        String value = this.values.get(name);
        if (value != null) {
            return value;
        }
        LumenOption option = this.options.get(name);
        return option == null ? null : option.defaultValue();
    }
}

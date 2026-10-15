package dev.elifian.chaoslumen.common.runtime.control.override;

import dev.elifian.chaoslumen.common.api.control.LumenOverrideInfo;
import java.util.Locale;

public record LumenOverrideTarget(LumenOverrideInfo.Kind kind, String name) implements Comparable<LumenOverrideTarget> {
    private static final char KEY_SEPARATOR = ':';

    public static LumenOverrideTarget of(LumenOverrideInfo info) {
        return new LumenOverrideTarget(info.kind(), info.target());
    }

    public static LumenOverrideTarget parseKey(String key) {
        int separator = key.indexOf(KEY_SEPARATOR);
        if (separator <= 0 || separator == key.length() - 1) {
            return null;
        }
        String kindName = key.substring(0, separator).toUpperCase(Locale.ROOT);
        for (LumenOverrideInfo.Kind kind : LumenOverrideInfo.Kind.values()) {
            if (kind.name().equals(kindName)) {
                return new LumenOverrideTarget(kind, key.substring(separator + 1));
            }
        }
        return null;
    }

    public String key() {
        return this.kind.name().toLowerCase(Locale.ROOT) + KEY_SEPARATOR + this.name;
    }

    @Override
    public int compareTo(LumenOverrideTarget other) {
        int byKind = this.kind.compareTo(other.kind);
        return byKind != 0 ? byKind : this.name.compareTo(other.name);
    }
}

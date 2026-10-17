package dev.elifian.avel.common.runtime.control.override;

import dev.elifian.avel.common.api.control.AvelOverrideInfo;
import java.util.Locale;

public record AvelOverrideTarget(AvelOverrideInfo.Kind kind, String name) implements Comparable<AvelOverrideTarget> {
    private static final char KEY_SEPARATOR = ':';

    public static AvelOverrideTarget of(AvelOverrideInfo info) {
        return new AvelOverrideTarget(info.kind(), info.target());
    }

    public static AvelOverrideTarget parseKey(String key) {
        int separator = key.indexOf(KEY_SEPARATOR);
        if (separator <= 0 || separator == key.length() - 1) {
            return null;
        }
        String kindName = key.substring(0, separator).toUpperCase(Locale.ROOT);
        for (AvelOverrideInfo.Kind kind : AvelOverrideInfo.Kind.values()) {
            if (kind.name().equals(kindName)) {
                return new AvelOverrideTarget(kind, key.substring(separator + 1));
            }
        }
        return null;
    }

    public String key() {
        return this.kind.name().toLowerCase(Locale.ROOT) + KEY_SEPARATOR + this.name;
    }

    @Override
    public int compareTo(AvelOverrideTarget other) {
        int byKind = this.kind.compareTo(other.kind);
        return byKind != 0 ? byKind : this.name.compareTo(other.name);
    }
}

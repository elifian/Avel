package dev.elifian.chaoslumen.common.features.colorblindness;

import java.util.Locale;

public record LumenColorProfile(Deficiency deficiency, float severity, Method method, float strength,
        boolean isEnabled) {
    public static final float DEFAULT_STRENGTH = 1.0f;
    public static final float MAX_STRENGTH = 2.0f;
    public static final LumenColorProfile NONE = new LumenColorProfile(Deficiency.NONE, 0.0f, Method.LIGHTNESS,
            DEFAULT_STRENGTH, false);

    public LumenColorProfile {
        severity = Math.max(0.0f, Math.min(1.0f, severity));
        strength = Math.max(0.0f, Math.min(MAX_STRENGTH, strength));
    }

    public boolean corrects() {
        return this.isEnabled && this.deficiency != Deficiency.NONE && this.severity > 0.0f && this.strength > 0.0f;
    }

    public LumenColorProfile withMethod(Method method) {
        return new LumenColorProfile(this.deficiency, this.severity, method, this.strength, this.isEnabled);
    }

    public LumenColorProfile withStrength(float strength) {
        return new LumenColorProfile(this.deficiency, this.severity, this.method, strength, this.isEnabled);
    }

    public LumenColorProfile withSeverity(float severity) {
        return new LumenColorProfile(this.deficiency, severity, this.method, this.strength, this.isEnabled);
    }

    public LumenColorProfile withEnabled(boolean isEnabled) {
        return new LumenColorProfile(this.deficiency, this.severity, this.method, this.strength, isEnabled);
    }

    public enum Deficiency {
        NONE,
        PROTAN,
        DEUTAN,
        TRITAN;

        public String configName() {
            return this == NONE ? null : this.name().toLowerCase(Locale.ROOT);
        }

        public static Deficiency ofConfigName(String name) {
            for (Deficiency deficiency : values()) {
                if (deficiency != NONE && deficiency.configName().equals(name)) {
                    return deficiency;
                }
            }
            return NONE;
        }
    }

    public enum Method {
        LIGHTNESS(1),
        COLOR(2),
        BOTH(3);

        private final int shaderBits;

        Method(int shaderBits) {
            this.shaderBits = shaderBits;
        }

        public int shaderBits() {
            return this.shaderBits;
        }

        public String configName() {
            return this.name().toLowerCase(Locale.ROOT);
        }

        public static Method ofConfigName(String name) {
            for (Method method : values()) {
                if (method.configName().equals(name)) {
                    return method;
                }
            }
            return LIGHTNESS;
        }

        public static Method recommendedFor(Deficiency deficiency) {
            return deficiency == Deficiency.DEUTAN ? LIGHTNESS : COLOR;
        }
    }
}

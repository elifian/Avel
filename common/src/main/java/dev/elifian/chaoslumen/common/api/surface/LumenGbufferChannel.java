package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Objects;

/**
 * Where the active pack stores one LumenSurfaceField: components components (for example "g"
 * or "rgb") of colortex<colorTarget>, encoded with encoding. isViewSpace is only
 * meaningful for LumenSurfaceField.NORMAL: the pack stores view-space instead of world-space normals.
 */
@ChaosApi.Since("0.1.0")
public record LumenGbufferChannel(LumenSurfaceField field, int colorTarget, String components,
        LumenSurfaceEncoding encoding, boolean isViewSpace) {
    /** Highest colortex index a channel may name. */
    public static final int MAX_COLOR_TARGET = 15;

    private static final String COMPONENT_NAMES = "rgba";

    public LumenGbufferChannel {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(encoding, "encoding");
        if (colorTarget < 0 || colorTarget > MAX_COLOR_TARGET) {
            throw new IllegalArgumentException("target " + colorTarget + " is not a colortex index 0.."
                    + MAX_COLOR_TARGET);
        }
        if (!encoding.canStore(field)) {
            throw new IllegalArgumentException(encoding + " cannot store " + field);
        }
        validateComponents(field, components, encoding);
    }

    private static void validateComponents(LumenSurfaceField field, String components, LumenSurfaceEncoding encoding) {
        Objects.requireNonNull(components, "components");
        if (components.chars().anyMatch(component -> COMPONENT_NAMES.indexOf(component) < 0)
                || components.chars().distinct().count() != components.length()) {
            throw new IllegalArgumentException("components '" + components + "' must be distinct letters of "
                    + COMPONENT_NAMES);
        }
        int count = components.length();
        int stored = encoding.storedComponentCount(field);
        boolean hasExactNormalCount = field != LumenSurfaceField.NORMAL || count == stored;
        if (count < field.minimumStoredComponents() || count > stored || !hasExactNormalCount) {
            throw new IllegalArgumentException(field + " encoded as " + encoding + " cannot be stored in "
                    + count + " component(s)");
        }
    }
}

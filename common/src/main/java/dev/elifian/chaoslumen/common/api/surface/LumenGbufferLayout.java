package dev.elifian.chaoslumen.common.api.surface;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * How the active pack lays out its G-buffer, read from the {@code "gbuffer"} section of the pack's
 * {@code chaoslumen_packcompat} file. Every pack maps {@link LumenSurfaceField#ALBEDO} to {@code colortex0 rgba}
 * unless the file says otherwise; the other fields are only mapped when the file names them.
 *
 * @param channels     mapped fields
 * @param isForwardLit whether gbuffers programs write lit colour (most Iris packs) rather than raw albedo
 * @param origin       resource the mapping came from, {@code "default"} without one
 */
public record LumenGbufferLayout(Map<LumenSurfaceField, LumenGbufferChannel> channels, boolean isForwardLit,
        String origin) {
    /** Origin of the layout used when no compat file describes the pack. */
    public static final String DEFAULT_ORIGIN = "default";

    private static final LumenGbufferChannel DEFAULT_ALBEDO = new LumenGbufferChannel(LumenSurfaceField.ALBEDO, 0,
            "rgba", LumenSurfaceEncoding.RAW, false);
    private static final LumenGbufferLayout DEFAULTS = new LumenGbufferLayout(
            Map.of(LumenSurfaceField.ALBEDO, DEFAULT_ALBEDO), true, DEFAULT_ORIGIN);

    public LumenGbufferLayout {
        EnumMap<LumenSurfaceField, LumenGbufferChannel> copy = new EnumMap<>(LumenSurfaceField.class);
        copy.put(LumenSurfaceField.ALBEDO, DEFAULT_ALBEDO);
        copy.putAll(channels);
        channels = Collections.unmodifiableMap(copy);
    }

    /** Layout of a pack without a G-buffer description: forward-lit, albedo in {@code colortex0}. */
    public static LumenGbufferLayout defaults() {
        return DEFAULTS;
    }

    /** Where the pack stores {@code field}, or {@code null} when it has no channel for it. */
    public LumenGbufferChannel channel(LumenSurfaceField field) {
        return this.channels.get(field);
    }
}

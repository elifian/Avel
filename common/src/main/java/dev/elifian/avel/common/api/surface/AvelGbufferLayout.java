package dev.elifian.avel.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * How the active pack lays out its G-buffer. Iris packs describe it in the "gbuffer" section of the pack's
 * compat.json in its support folder; native packs declare it with the {@code surface(...)} attribute of their targets.
 * Every pack maps AvelSurfaceField.ALBEDO to colortex0 rgba unless it says otherwise; the other fields are only
 * mapped when the pack names them.
 *
 * @param channels     mapped fields
 * @param isForwardLit whether gbuffers programs write lit colour (most packs) rather than raw albedo
 * @param isLinear     whether the lit colour in the albedo channel is linear light; false for display encoded colour, as
 *                     written by converted Iris packs, and for unlit albedo
 * @param origin       resource the mapping came from, "default" without one
 */
@ChaosApi.Since("0.1.0")
public record AvelGbufferLayout(Map<AvelSurfaceField, AvelGbufferChannel> channels, boolean isForwardLit, boolean isLinear, String origin) {
    /** Origin of the layout used when no compat file describes the pack. */
    public static final String DEFAULT_ORIGIN = "default";

    private static final AvelGbufferChannel DEFAULT_ALBEDO = new AvelGbufferChannel(AvelSurfaceField.ALBEDO, 0, "rgba", AvelSurfaceEncoding.RAW, false);
    private static final AvelGbufferLayout DEFAULTS = new AvelGbufferLayout(Map.of(AvelSurfaceField.ALBEDO, DEFAULT_ALBEDO), true, false, DEFAULT_ORIGIN);

    public AvelGbufferLayout {
        EnumMap<AvelSurfaceField, AvelGbufferChannel> copy = new EnumMap<>(AvelSurfaceField.class);
        copy.put(AvelSurfaceField.ALBEDO, DEFAULT_ALBEDO);
        copy.putAll(channels);
        channels = Collections.unmodifiableMap(copy);
    }

    /** Layout of a pack without a G-buffer description: forward-lit, albedo in colortex0. */
    public static AvelGbufferLayout defaults() {
        return DEFAULTS;
    }

    /** Where the pack stores field, or null when it has no channel for it. */
    public AvelGbufferChannel channel(AvelSurfaceField field) {
        return this.channels.get(field);
    }
}

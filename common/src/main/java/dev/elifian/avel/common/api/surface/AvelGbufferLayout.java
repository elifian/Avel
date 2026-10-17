package dev.elifian.avel.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * How the active pack lays out its G-buffer, read from the "gbuffer" section of the pack's
 * compat.json in its support folder. Every pack maps AvelSurfaceField.ALBEDO to colortex0 rgba
 * unless the file says otherwise; the other fields are only mapped when the file names them.
 *
 * @param channels     mapped fields
 * @param isForwardLit whether gbuffers programs write lit colour (most packs) rather than raw albedo
 * @param origin       resource the mapping came from, "default" without one
 */
@ChaosApi.Since("0.1.0")
public record AvelGbufferLayout(Map<AvelSurfaceField, AvelGbufferChannel> channels, boolean isForwardLit,
        String origin) {
    /** Origin of the layout used when no compat file describes the pack. */
    public static final String DEFAULT_ORIGIN = "default";

    private static final AvelGbufferChannel DEFAULT_ALBEDO = new AvelGbufferChannel(AvelSurfaceField.ALBEDO, 0,
            "rgba", AvelSurfaceEncoding.RAW, false);
    private static final AvelGbufferLayout DEFAULTS = new AvelGbufferLayout(
            Map.of(AvelSurfaceField.ALBEDO, DEFAULT_ALBEDO), true, DEFAULT_ORIGIN);
    private static final AvelGbufferLayout AVEL_STANDARD = new AvelGbufferLayout(Map.of(
            AvelSurfaceField.NORMAL,
            new AvelGbufferChannel(AvelSurfaceField.NORMAL, 1, "rgb", AvelSurfaceEncoding.SIGNED_UNORM, false),
            AvelSurfaceField.LIGHTMAP,
            new AvelGbufferChannel(AvelSurfaceField.LIGHTMAP, 2, "rg", AvelSurfaceEncoding.RAW, false),
            AvelSurfaceField.MATERIAL_ID,
            new AvelGbufferChannel(AvelSurfaceField.MATERIAL_ID, 2, "b", AvelSurfaceEncoding.UNORM8_ID, false)),
            true, "avel");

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

    /**
     * Fixed layout of native packs: forward-lit linear colour in colortex0 rgba, world-space normal in colortex1 rgb
     * as value * 0.5 + 0.5, lightmap in colortex2 rg and material id in colortex2 b as id / 255. Fragment hooks see
     * AVEL_GCOLOR_LINEAR defined for it.
     */
    public static AvelGbufferLayout avelStandard() {
        return AVEL_STANDARD;
    }

    /** Where the pack stores field, or null when it has no channel for it. */
    public AvelGbufferChannel channel(AvelSurfaceField field) {
        return this.channels.get(field);
    }
}

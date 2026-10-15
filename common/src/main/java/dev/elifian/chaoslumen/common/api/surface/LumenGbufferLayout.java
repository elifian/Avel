package dev.elifian.chaoslumen.common.api.surface;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * How the active pack lays out its G-buffer, read from the "gbuffer" section of the pack's
 * compat.json in its support folder. Every pack maps LumenSurfaceField.ALBEDO to colortex0 rgba
 * unless the file says otherwise; the other fields are only mapped when the file names them.
 *
 * @param channels     mapped fields
 * @param isForwardLit whether gbuffers programs write lit colour (most packs) rather than raw albedo
 * @param origin       resource the mapping came from, "default" without one
 */
@ChaosApi.Since("0.1.0")
public record LumenGbufferLayout(Map<LumenSurfaceField, LumenGbufferChannel> channels, boolean isForwardLit,
        String origin) {
    /** Origin of the layout used when no compat file describes the pack. */
    public static final String DEFAULT_ORIGIN = "default";

    private static final LumenGbufferChannel DEFAULT_ALBEDO = new LumenGbufferChannel(LumenSurfaceField.ALBEDO, 0,
            "rgba", LumenSurfaceEncoding.RAW, false);
    private static final LumenGbufferLayout DEFAULTS = new LumenGbufferLayout(
            Map.of(LumenSurfaceField.ALBEDO, DEFAULT_ALBEDO), true, DEFAULT_ORIGIN);
    private static final LumenGbufferLayout LUMEN_STANDARD = new LumenGbufferLayout(Map.of(
            LumenSurfaceField.NORMAL,
            new LumenGbufferChannel(LumenSurfaceField.NORMAL, 1, "rgb", LumenSurfaceEncoding.SIGNED_UNORM, false),
            LumenSurfaceField.LIGHTMAP,
            new LumenGbufferChannel(LumenSurfaceField.LIGHTMAP, 2, "rg", LumenSurfaceEncoding.RAW, false),
            LumenSurfaceField.MATERIAL_ID,
            new LumenGbufferChannel(LumenSurfaceField.MATERIAL_ID, 2, "b", LumenSurfaceEncoding.UNORM8_ID, false)),
            true, "lumen");

    public LumenGbufferLayout {
        EnumMap<LumenSurfaceField, LumenGbufferChannel> copy = new EnumMap<>(LumenSurfaceField.class);
        copy.put(LumenSurfaceField.ALBEDO, DEFAULT_ALBEDO);
        copy.putAll(channels);
        channels = Collections.unmodifiableMap(copy);
    }

    /** Layout of a pack without a G-buffer description: forward-lit, albedo in colortex0. */
    public static LumenGbufferLayout defaults() {
        return DEFAULTS;
    }

    /**
     * Fixed layout of native packs: forward-lit linear colour in colortex0 rgba, world-space normal in colortex1 rgb
     * as value * 0.5 + 0.5, lightmap in colortex2 rg and material id in colortex2 b as id / 255. Fragment hooks see
     * LUMEN_GCOLOR_LINEAR defined for it.
     */
    public static LumenGbufferLayout lumenStandard() {
        return LUMEN_STANDARD;
    }

    /** Where the pack stores field, or null when it has no channel for it. */
    public LumenGbufferChannel channel(LumenSurfaceField field) {
        return this.channels.get(field);
    }
}

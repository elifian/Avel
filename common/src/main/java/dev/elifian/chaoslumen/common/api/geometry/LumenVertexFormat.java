package dev.elifian.chaoslumen.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.List;

/**
 * Vertex layout of foreign geometry, translated into the lumen_* vertex fields that pack programs read.
 *
 * @param attributes GLSL inputs such as "uvec4 vPosition", bound to locations in list order
 * @param declarations uniforms, constants and helper functions placed before main
 * @param init statements that fill lumen_position (camera-relative), lumen_color, lumen_uv0, lumen_uv2
 *        (normalized lightmap coordinate), lumen_normal and the other lumen_* fields
 * @param usesSurfaceDetail untextured geometry samples a tiling grayscale detail texture instead of white, where
 *        lumen_uv0 of 1.0 spans 16 blocks at 4 texels per block
 */
@ChaosApi.Since("0.1.0")
public record LumenVertexFormat(String name, List<String> attributes, String declarations, String init,
        boolean usesSurfaceDetail) {
    public LumenVertexFormat {
        attributes = List.copyOf(attributes);
    }
}

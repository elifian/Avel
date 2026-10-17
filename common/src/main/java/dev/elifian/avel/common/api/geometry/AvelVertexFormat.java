package dev.elifian.avel.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;

import java.util.List;

/**
 * Vertex layout of foreign geometry, translated into the avel_* vertex fields that pack programs read.
 *
 * @param attributes GLSL inputs such as "uvec4 vPosition", bound to locations in list order
 * @param declarations uniforms, constants and helper functions placed before main
 * @param init statements that fill avel_position (camera-relative), avel_color, avel_uv0, avel_uv2
 *        (normalized lightmap coordinate), avel_normal and the other avel_* fields
 * @param usesSurfaceDetail untextured geometry samples a tiling grayscale detail texture instead of white, where
 *        avel_uv0 of 1.0 spans 16 blocks at 4 texels per block
 */
@ChaosApi.Since("0.1.0")
public record AvelVertexFormat(String name, List<String> attributes, String declarations, String init,
        boolean usesSurfaceDetail) {
    public AvelVertexFormat {
        attributes = List.copyOf(attributes);
    }
}

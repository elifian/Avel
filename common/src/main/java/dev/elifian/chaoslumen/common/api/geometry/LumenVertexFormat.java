package dev.elifian.chaoslumen.common.api.geometry;

import java.util.List;

/**
 * Vertex layout of foreign geometry. {@code attributes} are GLSL declarations bound to locations in list order
 * (for example {@code "uvec4 vPosition"}); {@code declarations} adds uniforms, constants and helpers; {@code init}
 * holds statements that fill the {@code lumen_position}, {@code lumen_color}, {@code lumen_uv0},
 * {@code lumen_uv2}, {@code lumen_normal} and other {@code lumen_*} vertex fields consumed by pack programs.
 * {@code lumen_position} is camera-relative and {@code lumen_uv2} is the normalized lightmap coordinate.
 * Untextured geometry samples white as its albedo; with {@code usesSurfaceDetail} it samples a tiling grayscale
 * detail texture instead, where {@code lumen_uv0} of 1.0 spans 16 blocks at 4 texels per block.
 */
public record LumenVertexFormat(String name, List<String> attributes, String declarations, String init,
        boolean usesSurfaceDetail) {
    public LumenVertexFormat {
        attributes = List.copyOf(attributes);
    }
}

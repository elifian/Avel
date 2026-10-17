package dev.elifian.avel.common.glsl.transform.rewrite;

import java.util.Map;

final class AvelPackAttributes {
    private static final Map<String, Attribute> SUPPLIED_BY_VERTEX_LAYOUT = Map.ofEntries(
            Map.entry("mc_Entity", new Attribute("avel_vertex_entity()", "ivec2")),
            Map.entry("mc_midTexCoord", new Attribute("avel_vertex_mid_tex()", "vec2")),
            Map.entry("at_tangent", new Attribute("avel_vertex_tangent()", "vec4")),
            Map.entry("at_midBlock", new Attribute("avel_vertex_mid_block()", "vec4")),
            Map.entry("at_velocity", new Attribute("avel_vertex_velocity()", "vec3")),
            Map.entry("mc_chunkFade", new Attribute("1.0", "float")),
            Map.entry("vaPosition", new Attribute("(avel_vertex_position().xyz - chunkOffset)", "vec3")),
            Map.entry("vaColor", new Attribute("avel_vertex_color()", "vec4")),
            Map.entry("vaUV0", new Attribute("avel_vertex_uv0()", "vec2")),
            Map.entry("vaUV1", new Attribute("ivec2(avel_vertex_uv1())", "ivec2")),
            Map.entry("vaUV2", new Attribute("ivec2(avel_vertex_uv2() * 256.0 - 8.0)", "ivec2")),
            Map.entry("vaNormal", new Attribute("avel_vertex_normal()", "vec3")));

    private AvelPackAttributes() {
    }

    static Attribute find(String name) {
        return SUPPLIED_BY_VERTEX_LAYOUT.get(name);
    }

    static boolean isSuppliedByVertexLayout(String name) {
        return SUPPLIED_BY_VERTEX_LAYOUT.containsKey(name);
    }

    record Attribute(String expression, String type) {
    }
}

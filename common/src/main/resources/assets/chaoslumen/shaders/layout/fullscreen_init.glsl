void lumen_vertex_init() {
    vec2 corner = vec2(float((gl_VertexID & 1) << 2), float((gl_VertexID & 2) << 1)) - 1.0;
    lumen_position = vec3(corner, 0.0);
    lumen_color = vec4(1.0);
    lumen_uv0 = corner * 0.5 + 0.5;
    lumen_uv1 = vec2(0.0, 10.0);
    lumen_uv2 = vec2(1.0);
    lumen_normal = vec3(0.0, 0.0, 1.0);
    lumen_entity = ivec2(0);
    lumen_midTexCoord = vec2(0.5);
    lumen_tangent = vec4(1.0, 0.0, 0.0, 1.0);
    lumen_midBlock = vec4(0.0);
    lumen_emissionPaletteIndex = 0;
    lumen_velocity = vec3(0.0);
}

void avel_vertex_init() {
    vec2 corner = vec2(float((gl_VertexID & 1) << 1), float(gl_VertexID & 2));
    avel_position = vec3(corner, 0.0);
    avel_color = vec4(1.0);
    avel_uv0 = corner;
    avel_uv1 = vec2(0.0, 10.0);
    avel_uv2 = vec2(1.0);
    avel_normal = vec3(0.0, 0.0, 1.0);
    avel_entity = ivec2(0);
    avel_midTexCoord = vec2(0.5);
    avel_tangent = vec4(1.0, 0.0, 0.0, 1.0);
    avel_midBlock = vec4(0.0);
    avel_emissionPaletteIndex = 0;
    avel_velocity = vec3(0.0);
}

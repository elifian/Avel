void avel_vertex_init() {
    avel_position = vec3(0.0);
    avel_color = vec4(1.0);
    avel_uv0 = vec2(0.0);
    avel_uv1 = vec2(0.0, 10.0);
    avel_uv2 = vec2(248.0 / 256.0);
    avel_normal = vec3(0.0, 1.0, 0.0);
    avel_entity = ivec2(0);
    avel_midTexCoord = vec2(0.0);
    avel_tangent = vec4(1.0, 0.0, 0.0, 1.0);
    avel_unpackMidBlock(vec4(0.0));
    avel_velocity = vec3(0.0);

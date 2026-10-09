void lumen_vertex_init() {
    lumen_position = vec3(0.0);
    lumen_color = vec4(1.0);
    lumen_uv0 = vec2(0.0);
    lumen_uv1 = vec2(0.0, 10.0);
    lumen_uv2 = vec2(248.0 / 256.0);
    lumen_normal = vec3(0.0, 1.0, 0.0);
    lumen_entity = ivec2(0);
    lumen_midTexCoord = vec2(0.0);
    lumen_tangent = vec4(1.0, 0.0, 0.0, 1.0);
    lumen_unpackMidBlock(vec4(0.0));
    lumen_velocity = vec3(0.0);

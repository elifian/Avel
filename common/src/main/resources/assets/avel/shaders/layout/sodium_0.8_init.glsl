uvec3 avel_sodium_deinterleave(uvec2 data) {
    uvec3 hi = (uvec3(data.x) >> uvec3(0u, 10u, 20u)) & 0x3FFu;
    uvec3 lo = (uvec3(data.y) >> uvec3(0u, 10u, 20u)) & 0x3FFu;
    return (hi << 10u) | lo;
}
void avel_vertex_init() {
    vec3 local = vec3(avel_sodium_deinterleave(a_Position)) * AVEL_SODIUM_VERTEX_SCALE + AVEL_SODIUM_VERTEX_OFFSET;
    avel_position = local + avel_sodium_regionOffset + avel_sodium_drawTranslation(a_LightAndData.w);
    avel_color = a_Color;
    vec2 texBias = mix(vec2(-1.0), vec2(1.0), bvec2(a_TexCoord >> AVEL_SODIUM_TEXTURE_BITS));
    avel_uv0 = texBias * avel_sodium_texCoordShrink
            + vec2(a_TexCoord & AVEL_SODIUM_TEXTURE_MAX_VALUE) / float(AVEL_SODIUM_TEXTURE_MAX_COORD);
    avel_uv1 = vec2(0.0, 10.0);
    avel_uv2 = (vec2(a_LightAndData.xy) + AVEL_SODIUM_LIGHT_BIAS) / 256.0;
    avel_albedoLodBias = avel_sodium_albedoLodBias(a_LightAndData.z);
    avel_sodium_extended();
}

uvec3 lumen_sodium_deinterleave(uvec2 data) {
    uvec3 hi = (uvec3(data.x) >> uvec3(0u, 10u, 20u)) & 0x3FFu;
    uvec3 lo = (uvec3(data.y) >> uvec3(0u, 10u, 20u)) & 0x3FFu;
    return (hi << 10u) | lo;
}
void lumen_vertex_init() {
    vec3 local = vec3(lumen_sodium_deinterleave(a_Position)) * LUMEN_SODIUM_VERTEX_SCALE + LUMEN_SODIUM_VERTEX_OFFSET;
    lumen_position = local + lumen_sodium_regionOffset + lumen_sodium_drawTranslation(a_LightAndData.w);
    lumen_color = a_Color;
    vec2 texBias = mix(vec2(-1.0), vec2(1.0), bvec2(a_TexCoord >> LUMEN_SODIUM_TEXTURE_BITS));
    lumen_uv0 = texBias * lumen_sodium_texCoordShrink
            + vec2(a_TexCoord & LUMEN_SODIUM_TEXTURE_MAX_VALUE) / float(LUMEN_SODIUM_TEXTURE_MAX_COORD);
    lumen_uv1 = vec2(0.0, 10.0);
    lumen_uv2 = (vec2(a_LightAndData.xy) + 8.0) / 256.0;
    lumen_albedoLodBias = lumen_sodium_albedoLodBias(a_LightAndData.z);
    lumen_sodium_extended();
}

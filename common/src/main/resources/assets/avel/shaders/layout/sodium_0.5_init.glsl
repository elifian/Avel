void avel_vertex_init() {
    uint drawId = (a_PosId.w >> 8u) & 0xFFu;
    vec3 local = vec3(a_PosId.xyz) * AVEL_SODIUM_VERTEX_SCALE + AVEL_SODIUM_VERTEX_OFFSET;
    avel_position = local + avel_sodium_regionOffset + avel_sodium_drawTranslation(drawId);
    avel_color = a_Color;
    avel_uv0 = a_TexCoord * AVEL_SODIUM_TEXTURE_SCALE;
    avel_uv1 = vec2(0.0, 10.0);
    avel_uv2 = (vec2(a_LightCoord) + 8.0) / 256.0;
    avel_albedoLodBias = avel_sodium_albedoLodBias(a_PosId.w);
    avel_sodium_extended();
}

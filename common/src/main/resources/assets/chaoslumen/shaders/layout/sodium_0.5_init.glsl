void lumen_vertex_init() {
    uint drawId = (a_PosId.w >> 8u) & 0xFFu;
    vec3 local = vec3(a_PosId.xyz) * LUMEN_SODIUM_VERTEX_SCALE + LUMEN_SODIUM_VERTEX_OFFSET;
    lumen_position = local + lumen_sodium_regionOffset + lumen_sodium_drawTranslation(drawId);
    lumen_color = a_Color;
    lumen_uv0 = a_TexCoord * LUMEN_SODIUM_TEXTURE_SCALE;
    lumen_uv1 = vec2(0.0, 10.0);
    lumen_uv2 = (vec2(a_LightCoord) + 8.0) / 256.0;
    lumen_albedoLodBias = lumen_sodium_albedoLodBias(a_PosId.w);
    lumen_sodium_extended();
}

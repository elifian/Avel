const uint LUMEN_SODIUM_MATERIAL_USES_MIPMAPS = 1u;
const float LUMEN_SODIUM_BASE_LEVEL_LOD_BIAS = -16.0;
flat out float lumen_albedoLodBias;
float lumen_sodium_upscaleLodBias() {
    return lumenRenderScale > 0.0 ? min(log2(lumenRenderScale), 0.0) : 0.0;
}
float lumen_sodium_albedoLodBias(uint materialBits) {
    return (materialBits & LUMEN_SODIUM_MATERIAL_USES_MIPMAPS) != 0u ? lumen_sodium_upscaleLodBias()
            : LUMEN_SODIUM_BASE_LEVEL_LOD_BIAS;
}
vec3 lumen_sodium_drawTranslation(uint id) {
    return vec3((uvec3(id) >> uvec3(5u, 0u, 2u)) & uvec3(7u, 3u, 7u)) * 16.0;
}
void lumen_sodium_extended() {
    lumen_normal = normalize(lumen_Normal.xyz);
    lumen_entity = ivec2(int(lumen_Entity >> 1u) - 1, (lumen_Entity & 1u) != 0u ? 1 : -1);
    lumen_midTexCoord = lumen_MidTexCoord;
    lumen_tangent = lumen_Tangent;
    lumen_unpackMidBlock(lumen_MidBlock);
    lumen_velocity = vec3(0.0);
}

const uint AVEL_SODIUM_MATERIAL_USES_MIPMAPS = 1u;
const float AVEL_SODIUM_BASE_LEVEL_LOD_BIAS = -16.0;
flat out float avel_albedoLodBias;
float avel_sodium_upscaleLodBias() {
    return avelRenderScale > 0.0 ? min(log2(avelRenderScale), 0.0) : 0.0;
}
float avel_sodium_albedoLodBias(uint materialBits) {
    return (materialBits & AVEL_SODIUM_MATERIAL_USES_MIPMAPS) != 0u ? avel_sodium_upscaleLodBias()
            : AVEL_SODIUM_BASE_LEVEL_LOD_BIAS;
}
vec3 avel_sodium_drawTranslation(uint id) {
    return vec3((uvec3(id) >> uvec3(5u, 0u, 2u)) & uvec3(7u, 3u, 7u)) * 16.0;
}
void avel_sodium_extended() {
    avel_normal = normalize(avel_Normal.xyz);
    avel_entity = ivec2(int(avel_Entity >> 1u) - 1, (avel_Entity & 1u) != 0u ? 1 : -1);
    avel_midTexCoord = avel_MidTexCoord;
    avel_tangent = avel_Tangent;
    avel_unpackMidBlock(avel_MidBlock);
    avel_velocity = vec3(0.0);
}

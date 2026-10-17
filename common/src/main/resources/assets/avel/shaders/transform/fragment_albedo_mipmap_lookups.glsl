#define AVEL_ALBEDO_LOD_BIAS avel_albedoLodBias
flat in float avel_albedoLodBias;
vec4 avel_albedoTexture(sampler2D albedo, vec2 uv) {
    return texture(albedo, uv, avel_albedoLodBias);
}
vec4 avel_albedoTexture(sampler2D albedo, vec2 uv, float bias) {
    return texture(albedo, uv, bias + avel_albedoLodBias);
}
vec4 avel_albedoTextureLod(sampler2D albedo, vec2 uv, float lod) {
    return textureLod(albedo, uv, lod + avel_albedoLodBias);
}
vec4 avel_albedoTextureGrad(sampler2D albedo, vec2 uv, vec2 uvDx, vec2 uvDy) {
    float gradientScale = exp2(avel_albedoLodBias);
    return textureGrad(albedo, uv, uvDx * gradientScale, uvDy * gradientScale);
}

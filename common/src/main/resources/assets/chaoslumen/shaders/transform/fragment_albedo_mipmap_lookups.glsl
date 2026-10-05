#define LUMEN_ALBEDO_LOD_BIAS lumen_albedoLodBias
flat in float lumen_albedoLodBias;
vec4 lumen_albedoTexture(sampler2D albedo, vec2 uv) {
    return texture(albedo, uv, lumen_albedoLodBias);
}
vec4 lumen_albedoTexture(sampler2D albedo, vec2 uv, float bias) {
    return texture(albedo, uv, bias + lumen_albedoLodBias);
}
vec4 lumen_albedoTextureLod(sampler2D albedo, vec2 uv, float lod) {
    return textureLod(albedo, uv, lod + lumen_albedoLodBias);
}
vec4 lumen_albedoTextureGrad(sampler2D albedo, vec2 uv, vec2 uvDx, vec2 uvDy) {
    float gradientScale = exp2(lumen_albedoLodBias);
    return textureGrad(albedo, uv, uvDx * gradientScale, uvDy * gradientScale);
}

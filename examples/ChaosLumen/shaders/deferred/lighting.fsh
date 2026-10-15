#version 450 core

#include "/lib/lighting.glsl"
#include "/lib/deferred.glsl"

uniform sampler2D depthtex0;

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;

void main() {
    color = texture(sceneTex, texcoord);
    vec4 normalData = texture(normalTex, texcoord);
    if (!isUnlit(normalData)) {
        return;
    }
    vec4 surfaceData = texture(surfaceTex, texcoord);
    int material = lumen_decodeMaterial(surfaceData);
    float smoothness = material == MATERIAL_END_STONE ? 0.0 : surfaceData.a;
    vec3 viewPosition = lumen_toView(texcoord, texture(depthtex0, texcoord).r);
    vec3 viewNormal = mat3(gbufferModelView) * lumen_decodeNormal(normalData);
    vec3 albedo = color.rgb;
    color.rgb = shade(albedo, lumen_decodeLightmap(surfaceData), viewPosition, viewNormal, material,
            unlitAo(normalData), smoothness);
#ifdef EMISSION
    if (material == MATERIAL_EMISSIVE) {
        color.rgb += emission(lumen_toLinear(albedo));
    }
#endif
}

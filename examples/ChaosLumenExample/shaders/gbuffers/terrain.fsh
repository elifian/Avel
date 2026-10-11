#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D gtexture;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;
in float ao;
in vec3 viewPosition;
in vec3 viewNormal;
flat in int material;

/* RENDERTARGETS: 0,1,2 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 normalData;
layout(location = 2) out vec4 surfaceData;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (albedo.a < 0.1) {
        discard;
    }
    vec3 linear = lumen_toLinear(albedo.rgb);
    if (material == MATERIAL_LAVA) {
        color = vec4(lavaColor(linear, lumen_toWorld(viewPosition)), 1.0);
    } else {
        float smoothness = material == MATERIAL_SOLID && tint.b < 0.98 ? albedo.g * albedo.g : 0.0;
        color = vec4(shade(albedo.rgb, lightmapCoord, viewPosition, viewNormal, material, ao, smoothness), albedo.a);
        if (material == MATERIAL_EMISSIVE) {
            color.rgb += emission(linear);
        }
    }
    normalData = lumen_encodeNormal(mat3(gbufferModelViewInverse) * viewNormal);
    surfaceData = lumen_encodeSurface(lightmapCoord, material);
}

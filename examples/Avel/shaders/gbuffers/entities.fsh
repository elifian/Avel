#version 450 core

#include "/lib/lighting.glsl"

uniform sampler2D gtexture;
uniform vec4 entityColor;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;
in vec3 viewPosition;
in vec3 viewNormal;

layout(location = 0) out vec4 color;
layout(location = 1) out vec4 normalData;
layout(location = 2) out vec4 surfaceData;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (avel_isAlphaTested && albedo.a < 0.1) {
        discard;
    }
    albedo.rgb = mix(albedo.rgb, entityColor.rgb, entityColor.a);
    // Vanilla draws spectator and invisible entities with vertex alpha 0.15, which nearly vanishes over shaded scenes.
    if (tint.a < 0.5) {
        albedo.a = min(albedo.a * 2.5, 1.0);
    }
    color = vec4(shade(albedo.rgb, lightmapCoord, viewPosition, viewNormal, MATERIAL_SOLID, 1.0, 0.0), albedo.a);
    normalData = avel_encodeNormal(mat3(gbufferModelViewInverse) * viewNormal);
    surfaceData = avel_encodeSurface(lightmapCoord, MATERIAL_DETAIL);
}

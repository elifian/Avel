#version 450 core

#include "/lib/lighting.glsl"

uniform sampler2D gtexture;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;
in vec3 viewPosition;
in vec3 viewNormal;

layout(location = 0) out vec4 color;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (albedo.a < 0.1) {
        discard;
    }
    vec3 lit = shade(albedo.rgb, lightmapCoord, viewPosition, viewNormal, MATERIAL_PLANT, 1.0, 0.0);
    lit = mix(lit, vec3(lumen_luminance(lit)), 0.6);
    color = vec4(lit * albedo.a, albedo.a);
}

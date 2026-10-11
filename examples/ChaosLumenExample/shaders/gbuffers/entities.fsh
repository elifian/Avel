#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D gtexture;
uniform vec4 entityColor;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;
in vec3 viewPosition;
in vec3 viewNormal;

/* RENDERTARGETS: 0,1,2 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 normalData;
layout(location = 2) out vec4 surfaceData;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (albedo.a < 0.1) {
        discard;
    }
    albedo.rgb = mix(albedo.rgb, entityColor.rgb, entityColor.a);
    color = vec4(shade(albedo.rgb, lightmapCoord, viewPosition, viewNormal, MATERIAL_SOLID, 1.0, 0.0), albedo.a);
    normalData = lumen_encodeNormal(mat3(gbufferModelViewInverse) * viewNormal);
    surfaceData = lumen_encodeSurface(lightmapCoord, MATERIAL_SOLID);
}

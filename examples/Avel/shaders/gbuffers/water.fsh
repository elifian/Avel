#version 450 core

#include "/lib/water.glsl"

uniform sampler2D gtexture;
uniform sampler2D depthtex1;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;
in vec3 viewPosition;
in vec3 viewNormal;
flat in int isWater;

layout(location = 0) out vec4 color;
layout(location = 1) out vec4 normalData;
layout(location = 2) out vec4 surfaceData;
layout(location = 3) out vec4 waterData;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (isWater == 1) {
        vec2 screen = gl_FragCoord.xy / vec2(viewWidth, viewHeight);
        float floorDepth = texture(depthtex1, screen).r;
        float thickness = 64.0;
        if (floorDepth < 1.0) {
            vec4 floorView = gbufferProjectionInverse * vec4(vec3(screen, floorDepth) * 2.0 - 1.0, 1.0);
            thickness = length(floorView.xyz / floorView.w) - length(viewPosition);
        }
        vec4 water = shadeWater(tint.rgb, texture(gtexture, texcoord), lightmapCoord, viewPosition, viewNormal,
                thickness);
        color = water;
        waterData = vec4(waterReflectionHue(tint.rgb), water.a);
        vec3 worldNormal = normalize(mat3(gbufferModelViewInverse) * viewNormal);
        vec3 waveNormal = waterNormal(avel_pixelSnap(avel_toWorld(viewPosition), worldNormal), worldNormal);
        normalData = avel_encodeNormal(waveNormal);
        surfaceData = avel_encodeSurface(lightmapCoord, MATERIAL_WATER);
        return;
    }
    if (albedo.a < 0.01) {
        discard;
    }
    color = vec4(shade(albedo.rgb, lightmapCoord, viewPosition, viewNormal, MATERIAL_SOLID, 1.0, 0.0), albedo.a);
    normalData = vec4(0.0);
    surfaceData = vec4(0.0);
    waterData = vec4(0.0);
}

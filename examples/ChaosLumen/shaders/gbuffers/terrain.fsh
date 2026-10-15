#version 450 core

#include "/lib/lighting.glsl"
#include "/lib/deferred.glsl"

uniform sampler2D gtexture;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;
in float ao;
in vec3 viewPosition;
in vec3 viewNormal;
flat in int material;
in float lodLava;

layout(location = 0) out vec4 color;
layout(location = 1) out vec4 normalData;
layout(location = 2) out vec4 surfaceData;

const int LAVA_FRAMES = 20;

vec3 lodLavaAlbedo(vec3 world) {
    int tick = int(frameTimeCounter * 10.0) % (LAVA_FRAMES * 2 - 2);
    int frame = tick < LAVA_FRAMES ? tick : LAVA_FRAMES * 2 - 2 - tick;
    float footprint = length(fwidth(world.xz)) * 16.0;
    int size = footprint < 2.0 ? 1 : footprint < 4.0 ? 2 : 4;
    ivec2 origin = ivec2(fract(world.xz) * 16.0) / size * size;
    vec3 sum = vec3(0.0);
    for (int y = 0; y < size; y++) {
        for (int x = 0; x < size; x++) {
            sum += texelFetch(lavaStill, ivec2(origin.x + x, frame * 16 + origin.y + y), 0).rgb;
        }
    }
    vec3 boxed = sum / float(size * size);
    vec3 frameMean = vec3(0.833, 0.353, 0.071) * mix(1.09, 0.94, min(float(frame) / 10.0, 1.0));
    return mix(boxed, frameMean, smoothstep(4.0, 16.0, footprint));
}

bool defersLighting() {
    return renderStage == MC_RENDER_STAGE_TERRAIN_SOLID || renderStage == MC_RENDER_STAGE_TERRAIN_CUTOUT_MIPPED
            || renderStage == MC_RENDER_STAGE_TERRAIN_CUTOUT;
}

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (lumen_isAlphaTested && albedo.a < 0.1) {
        discard;
    }
    vec3 linear = lumen_toLinear(albedo.rgb);
    vec3 worldNormal = mat3(gbufferModelViewInverse) * viewNormal;
    normalData = lumen_encodeNormal(worldNormal);
    surfaceData = lumen_encodeSurface(lightmapCoord, material);
    if (material == MATERIAL_LAVA) {
        vec3 world = lumen_toWorld(viewPosition);
        if (lodLava > 0.5) {
            linear = lumen_toLinear(lodLavaAlbedo(world));
        }
        color = vec4(lavaColor(linear, world, worldNormal), 1.0);
    } else {
        float smoothness = material == MATERIAL_SOLID && tint.b < 0.98 ? albedo.g * albedo.g : 0.0;
        if (defersLighting()) {
            color = albedo;
            normalData = encodeUnlitNormal(worldNormal, ao);
            surfaceData.a = smoothness;
        } else {
            color = vec4(shade(albedo.rgb, lightmapCoord, viewPosition, viewNormal, material, ao, smoothness),
                    albedo.a);
#ifdef EMISSION
            if (material == MATERIAL_EMISSIVE) {
                color.rgb += emission(linear);
            }
#endif
        }
    }
    if (material == MATERIAL_END_STONE) {
        float red = albedo.r * albedo.r;
        surfaceData.a = red * red * 0.65;
    }
}

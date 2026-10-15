#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_NETHER_FOG_DENSITY;
uniform float menuOption_NETHER_STORM;
uniform float menuOption_NETHER_STORM_DENSITY;
uniform float menuOption_NETHER_AMBIENT;

const float LAVA_TOP = 14.0;
const int MAX_FLAKES = 150;
const int FLAKES = 50;
const vec3 FOG_COLOR = vec3(0.42, 0.11, 0.05);

float ceilingBottom(float x) {
    float jag = noise(vec2(x * 0.07, 1.0)) * 16.0 + noise(vec2(x * 0.29, 4.0)) * 9.0;
    return MENU_TEXELS - 12.0 - floor(jag);
}

float islandTop(float x, float layer) {
    return LAVA_TOP + floor(noise(vec2(x * 0.045 + layer * 17.0, layer)) * 34.0 - 12.0 + layer * 6.0);
}

vec3 lava(ivec2 texel) {
    float heat = noise(vec2(float(texel.x) * 0.2 + floor(ticks() / 6.0) * 0.1, float(texel.y) * 0.3));
    return mix(vec3(0.8, 0.25, 0.05), vec3(1.0, 0.7, 0.2), floor(heat * 4.0) / 3.0);
}

vec3 netherrack(ivec2 texel, float light) {
    vec3 rock = hash(texel) > 0.6 ? vec3(0.27, 0.08, 0.08) : vec3(0.4, 0.14, 0.13);
    return rock * light * menuOption_NETHER_AMBIENT;
}

float fogAmount(float depth) {
    float amount = 1.0 - exp(-depth * 0.9 * menuOption_NETHER_FOG_DENSITY);
    return floor(amount * 6.0 + 0.5) / 6.0;
}

vec3 ashFlakes(ivec2 texel, float width) {
    int count = int(float(FLAKES) * menuOption_NETHER_STORM_DENSITY * menuOption_NETHER_STORM);
    vec3 flake = vec3(0.0);
    for (int i = 0; i < MAX_FLAKES; i++) {
        if (i >= count) {
            break;
        }
        float seed = float(i);
        float fall = mod(ticks() * (0.25 + hash(vec2(seed, 1.0)) * 0.35) + hash(vec2(seed, 2.0)) * MENU_TEXELS,
                MENU_TEXELS);
        float drift = floor(sin(ticks() * 0.03 + seed * 1.7) * 4.0 + 0.5) + floor(ticks() * 0.05);
        ivec2 center = ivec2(mod(floor(hash(vec2(seed, 3.0)) * width + drift), width), floor(MENU_TEXELS - fall));
        if (texel == center) {
            bool isEmber = hash(vec2(seed, 4.0)) < 0.1;
            flake = isEmber ? vec3(1.0, 0.55, 0.15) : vec3(0.5, 0.46, 0.44);
        }
    }
    return flake;
}

void main() {
    ivec2 texel = menuTexel();
    float x = float(texel.x);
    float y = float(texel.y);
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    float lavaGlow = exp(-(y - LAVA_TOP) / 22.0);

    vec3 scene = mix(vec3(0.09, 0.02, 0.02), vec3(0.2, 0.05, 0.03), floor(lavaGlow * 6.0) / 6.0);
    scene = mix(scene, FOG_COLOR * 0.6, fogAmount(2.5));
    for (int layer = 0; layer < 2; layer++) {
        float depth = layer == 0 ? 1.0 : 0.4;
        float top = islandTop(x, float(layer));
        if (y < top) {
            float edge = top - y < 2.0 ? 1.15 : 1.0;
            vec3 rock = netherrack(texel, (0.35 + lavaGlow * 0.9) * edge) * (layer == 0 ? 0.55 : 1.0);
            scene = mix(rock, FOG_COLOR * (0.4 + lavaGlow * 0.4), fogAmount(depth));
        }
    }
    if (y < LAVA_TOP) {
        scene = lava(texel);
    }

    float ceiling = ceilingBottom(x);
    if (y >= ceiling) {
        float column = floor(x / 5.0);
        bool isGlowstone = hash(vec2(column, 9.0)) > 0.78 && y < ceiling + 5.0 && hash(texel) > 0.3;
        scene = isGlowstone ? vec3(1.0, 0.82, 0.45) : netherrack(texel, 0.45 + (y < ceiling + 2.0 ? 0.2 : 0.0));
    }

    vec3 flake = ashFlakes(texel, width);
    if (flake != vec3(0.0)) {
        scene = flake;
    }
    color = vec4(scene, 1.0);
}

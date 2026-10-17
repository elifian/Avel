#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_LAVA_BUBBLES;
uniform float menuOption_LAVA_EDGES;
uniform float menuOption_LAVA_SPARKS;

const int EMBERS = 40;
const float LAVA_TOP = 10.0;

vec3 lava(ivec2 texel) {
    float heat = noise(vec2(float(texel.x) * 0.2 + floor(ticks() / 6.0) * 0.1, float(texel.y) * 0.3));
    vec3 molten = mix(vec3(0.8, 0.25, 0.05), vec3(1.0, 0.7, 0.2), floor(heat * 4.0) / 3.0);
    float crust = step(LAVA_TOP - 2.0, float(texel.y)) * step(0.45, hash(vec2(texel.x / 2, 3)));
    return mix(molten, vec3(0.18, 0.12, 0.1), crust * menuOption_LAVA_EDGES);
}

void main() {
    ivec2 texel = menuTexel();
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    if (float(texel.y) < LAVA_TOP) {
        color = vec4(lava(texel), 1.0);
        return;
    }
    vec3 glow = vec3(0.0);
    for (int i = 0; i < EMBERS; i++) {
        float seed = float(i);
        float rise = mod(ticks() * (0.4 + hash(vec2(seed, 1.0)) * 0.6) + hash(vec2(seed, 2.0)) * MENU_TEXELS,
                MENU_TEXELS);
        float drift = floor(sin(ticks() * 0.04 + seed) * 3.0 + 0.5);
        ivec2 center = ivec2(floor(hash(vec2(seed, 3.0)) * width + drift), floor(rise + LAVA_TOP));
        if (texel == center) {
            float age = rise / MENU_TEXELS;
            glow = max(glow, mix(vec3(1.0, 0.85, 0.3), vec3(0.8, 0.25, 0.05), age) * (1.0 - age * 0.6));
        }
    }
    glow *= menuOption_LAVA_SPARKS;
    float column = floor(float(texel.x) / 6.0);
    float pop = mod(ticks() + hash(vec2(column, 5.0)) * 60.0, 60.0);
    ivec2 bubble = ivec2(column * 6.0 + 2.0, LAVA_TOP + floor(pop / 10.0));
    ivec2 offset = texel - bubble;
    if (menuOption_LAVA_BUBBLES > 0.5 && hash(vec2(column, 6.0)) > 0.6 && pop < 40.0
            && offset.x >= 0 && offset.x < 2 && offset.y >= 0 && offset.y < 2) {
        glow = vec3(1.0, 0.6, 0.15);
    }
    float heat = floor((1.0 - texcoord.y) * 8.0) / 8.0;
    color = vec4(glow + vec3(0.6, 0.15, 0.02) * heat * heat * 0.25, 1.0);
}

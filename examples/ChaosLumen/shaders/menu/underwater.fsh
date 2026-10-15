#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_UNDERWATERCOLOR_R;
uniform float menuOption_UNDERWATERCOLOR_G;
uniform float menuOption_UNDERWATERCOLOR_B;
uniform float menuOption_WATER_FOG_DENSITY;

const int BUBBLES = 22;
const vec3 WATER_FOG = vec3(0.02, 0.02, 0.2);

float bubble(ivec2 offset) {
    ivec2 size = abs(offset);
    if (max(size.x, size.y) > 2 || size.x + size.y == 4) {
        return 0.0;
    }
    if (offset == ivec2(-1, 1)) {
        return 1.0;
    }
    return max(size.x, size.y) == 2 ? 0.8 : 0.12;
}

void main() {
    ivec2 texel = menuTexel();
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    float bubbles = 0.0;
    for (int i = 0; i < BUBBLES; i++) {
        float seed = float(i);
        float speed = 0.6 + hash(vec2(seed, 1.0)) * 0.8;
        float rise = mod(ticks() * speed + hash(vec2(seed, 2.0)) * MENU_TEXELS, MENU_TEXELS + 8.0) - 4.0;
        float wobble = floor(sin(ticks() * 0.15 + seed) * 1.5 + 0.5);
        ivec2 center = ivec2(floor(hash(vec2(seed, 3.0)) * width + wobble), floor(rise));
        bubbles = max(bubbles, bubble(texel - center));
    }
    float light = floor(texcoord.y * 6.0) / 6.0;
    vec3 tint = vec3(menuOption_UNDERWATERCOLOR_R, menuOption_UNDERWATERCOLOR_G, menuOption_UNDERWATERCOLOR_B);
    vec3 water = mix(WATER_FOG, vec3(0.1, 0.25, 0.55), light) * tint;
    float fog = clamp(0.5 + menuOption_WATER_FOG_DENSITY * 0.2, 0.0, 0.95);
    color = vec4(mix(water, vec3(0.75, 0.88, 1.0), bubbles), max(fog, bubbles));
}

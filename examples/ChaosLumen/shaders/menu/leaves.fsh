#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_WAVING_PLANTS;
uniform float menuOption_WAVING_LEAVES;
uniform float menuOption_WAVING_STRENGTH;
uniform float menuOption_WAVING_SPEED;
uniform float menuOption_WAVING_RAIN;
uniform float menuHover_WAVING_RAIN;

const int LEAVES = 20;
const vec3 FOLIAGE = vec3(0.282, 0.71, 0.094);
const vec3 GRASS = vec3(0.486, 0.741, 0.42);
const float RAIN_SWAY = 2.5;

float rainAmount() {
    return floor(menuHover_WAVING_RAIN * 4.0) / 4.0;
}

float rainSway() {
    return 1.0 + rainAmount() * (RAIN_SWAY - 1.0) * menuOption_WAVING_RAIN;
}

bool raindrop(ivec2 texel) {
    ivec2 slanted = ivec2(texel.x + texel.y / 3, texel.y + int(ticks() * 3.0));
    ivec2 cell = slanted / ivec2(5, 12);
    ivec2 inside = slanted - cell * ivec2(5, 12);
    return inside.x == 0 && inside.y < 3 && hash(vec2(cell)) < rainAmount() * 0.6;
}

vec4 grass(ivec2 texel) {
    float y = float(texel.y);
    float sway = menuOption_WAVING_PLANTS * menuOption_WAVING_STRENGTH * rainSway();
    float shift = floor(sin(tickTime() * 1.6 * menuOption_WAVING_SPEED + float(texel.x) * 0.12) * y / 6.0 * sway + 0.5);
    float column = float(texel.x) - shift;
    float height = 3.0 + floor(hash(vec2(column, 1.0)) * 6.0);
    if (y >= height || hash(vec2(column, 2.0)) < 0.3) {
        return vec4(0.0);
    }
    return vec4(GRASS * mix(0.55, 1.0, y / height), 1.0);
}

void main() {
    ivec2 texel = menuTexel();
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    vec4 leaf = vec4(0.0);
    for (int i = 0; i < LEAVES; i++) {
        float seed = float(i);
        float speed = (0.25 + hash(vec2(seed, 1.0)) * 0.3) * menuOption_WAVING_SPEED;
        float fall = mod(ticks() * speed + hash(vec2(seed, 2.0)) * MENU_TEXELS,
                MENU_TEXELS + 6.0);
        float reach = 4.0 * menuOption_WAVING_LEAVES * menuOption_WAVING_STRENGTH * rainSway();
        float sway = floor(sin(ticks() * 0.05 * menuOption_WAVING_SPEED + seed) * reach + 0.5);
        ivec2 offset = texel - ivec2(floor(hash(vec2(seed, 3.0)) * width + sway), floor(MENU_TEXELS + 3.0 - fall));
        if (menuOption_WAVING_LEAVES > 0.5 && offset.x >= 0 && offset.x < 2 && offset.y >= 0 && offset.y < 2) {
            float shade = (offset.x + offset.y) == 1 ? 0.8 : 1.0;
            leaf = vec4(FOLIAGE * shade * (0.75 + hash(vec2(seed, 4.0)) * 0.4), 1.0);
        }
    }
    vec4 blades = grass(texel);
    if (blades.a > 0.0) {
        color = blades;
    } else if (leaf.a > 0.0) {
        color = leaf;
    } else {
        color = raindrop(texel) ? vec4(0.55, 0.65, 0.85, 0.6) : vec4(vec3(0.05, 0.06, 0.09), rainAmount() * 0.35);
    }
}

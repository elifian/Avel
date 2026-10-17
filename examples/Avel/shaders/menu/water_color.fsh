#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_WATERCOLOR_R;
uniform float menuOption_WATERCOLOR_G;
uniform float menuOption_WATERCOLOR_B;

const int BIOME_WATERS = 7;
const vec3 BIOME_WATER[BIOME_WATERS] = vec3[](vec3(0.247, 0.463, 0.894), vec3(0.271, 0.678, 0.949),
        vec3(0.263, 0.835, 0.933), vec3(0.38, 0.482, 0.392), vec3(0.227, 0.478, 0.416),
        vec3(0.239, 0.341, 0.839), vec3(0.224, 0.22, 0.788));
const float TICKS_PER_WATER = 40.0;
const float BLEND_TICKS = 8.0;

vec3 waterTint() {
    vec3 custom = vec3(menuOption_WATERCOLOR_R, menuOption_WATERCOLOR_G, menuOption_WATERCOLOR_B);
    if (any(greaterThan(abs(custom - 1.0), vec3(0.001)))) {
        return BIOME_WATER[0] * custom;
    }
    float cycle = ticks() / TICKS_PER_WATER;
    int current = int(floor(cycle)) % BIOME_WATERS;
    float blend = clamp((fract(cycle) * TICKS_PER_WATER - (TICKS_PER_WATER - BLEND_TICKS)) / BLEND_TICKS, 0.0, 1.0);
    return mix(BIOME_WATER[current], BIOME_WATER[(current + 1) % BIOME_WATERS], floor(blend * 4.0) / 4.0);
}

#include "/menu/water.glsl"

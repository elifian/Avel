#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_STARS;
uniform float menuOption_STAR_BRIGHTNESS;

const float SKY_STEPS = 12.0;
const float STAR_TEXELS = MENU_TEXELS * 3.0;
const float PARALLAX_TEXELS = 18.0;
const float POINTER_TEXELS = 54.0;

float star(ivec2 texel, float depth) {
    vec2 pointer = menuMouse / menuResolution - 0.5;
    ivec2 shifted = texel + ivec2(floor(pointer * PARALLAX_TEXELS * depth + 0.5)) + ivec2(depth * 4099.0);
    float twinkle = 0.55 + 0.45 * sin(tickTime() * 2.0 + hash(shifted + 7) * 40.0);
    return step(0.997, hash(shifted)) * twinkle * (0.5 + depth * 0.5);
}

void main() {
    ivec2 texel = ivec2(floor(aspectCoord() * STAR_TEXELS));
    float height = floor(texcoord.y * SKY_STEPS) / SKY_STEPS;
    vec3 sky = mix(vec3(0.01, 0.015, 0.04), vec3(0.03, 0.06, 0.11), height);
    float stars = max(star(texel, 0.4), star(texel, 1.0));
    ivec2 mouseTexel = ivec2(floor(menuMouse / menuResolution.y * STAR_TEXELS));
    ivec2 reach = abs(texel - mouseTexel);
    float near = max(POINTER_TEXELS - float(reach.x + reach.y), 0.0) / POINTER_TEXELS;
    stars *= (1.0 + floor(near * 4.0) / 4.0 * 1.5) * menuOption_STARS * menuOption_STAR_BRIGHTNESS;
    color = vec4(sky + vec3(stars * 0.8), 0.92);
}

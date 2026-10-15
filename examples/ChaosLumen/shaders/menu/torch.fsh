#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_BLOCK_LIGHT;
uniform float menuOption_BLOCKLIGHT_R;
uniform float menuOption_BLOCKLIGHT_G;
uniform float menuOption_BLOCKLIGHT_B;
uniform float menuOption_BLOCKLIGHT_FLICKER;
uniform float menuOption_EMISSION;
uniform float menuOption_EMISSION_STRENGTH;

const float BLOCK_TEXELS = 8.0;
const float TORCH_LEVEL = 14.0;
const float GLOWSTONE_LEVEL = 8.0;

vec4 torchSprite(ivec2 offset, vec3 flame) {
    if (offset.x < 0 || offset.x > 1 || offset.y < 0 || offset.y > 9) {
        return vec4(0.0);
    }
    if (offset.y < 7) {
        return vec4(vec3(0.42, 0.31, 0.17) * (offset.x == 0 ? 1.0 : 0.75), 1.0);
    }
    return vec4(offset.y == 9 ? mix(flame, vec3(1.0), 0.6) : flame, 1.0);
}

vec3 glowstoneSprite(ivec2 texel, float strength) {
    vec3 stone = mix(vec3(0.5, 0.36, 0.18), vec3(1.0, 0.86, 0.52), hash(texel / 2));
    return stone * (0.4 + 0.6 * min(strength, 1.0));
}

void main() {
    ivec2 texel = menuTexel();
    ivec2 block = ivec2(floor(vec2(texel) / BLOCK_TEXELS));
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    ivec2 torchBlock = ivec2(floor(width * 0.7 / BLOCK_TEXELS), 1);
    ivec2 torchTexel = torchBlock * int(BLOCK_TEXELS) + ivec2(3, -4);
    float flicker = menuOption_BLOCKLIGHT_FLICKER * step(0.5, hash(vec2(floor(ticks() / 3.0))));
    float reach = TORCH_LEVEL * menuOption_BLOCK_LIGHT - flicker;
    ivec2 distance = abs(block - torchBlock);
    float level = clamp(reach - float(distance.x + distance.y), 0.0, 15.0);
    vec3 tint = vec3(1.0, 0.72, 0.42) * vec3(menuOption_BLOCKLIGHT_R, menuOption_BLOCKLIGHT_G, menuOption_BLOCKLIGHT_B);
    vec3 light = tint * vanillaBrightness(level) * 0.9;
    float emission = menuOption_EMISSION * menuOption_EMISSION_STRENGTH;
    ivec2 glowstoneBlock = ivec2(floor(width * 0.3 / BLOCK_TEXELS), 1);
    if (block == glowstoneBlock) {
        color = vec4(glowstoneSprite(texel, emission), 1.0);
        return;
    }
    ivec2 glowDistance = abs(block - glowstoneBlock);
    float glowLevel = clamp(GLOWSTONE_LEVEL * emission - float(glowDistance.x + glowDistance.y), 0.0, 15.0);
    light += vec3(1.0, 0.8, 0.45) * vanillaBrightness(glowLevel) * 0.6 * step(0.5, glowLevel);
    vec4 sprite = torchSprite(texel - torchTexel, min(tint * 1.2, vec3(1.0)));
    color = vec4(mix(light, sprite.rgb, sprite.a), 1.0);
}

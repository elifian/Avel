#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_END_FOG_DENSITY;
uniform float menuOption_END_NEBULA;
uniform float menuOption_END_AMBIENT;
uniform float menuOption_END_PARTICLES;
uniform float menuOption_END_PARTICLES_BRIGHTNESS;

const float ISLAND_TOP = 30.0;
const int PILLARS = 5;
const int MOTES = 40;
const float HORIZON = 34.0;
const float SKY_STEPS = 10.0;
const vec3 ZENITH = vec3(0.17, 0.1, 0.26);
const vec3 HORIZON_GLOW = vec3(0.46, 0.29, 0.62);
const vec3 FOG_COLOR = vec3(0.36, 0.22, 0.5);

float fogAmount(float depth) {
    float amount = 1.0 - exp(-depth * 0.8 * menuOption_END_FOG_DENSITY);
    return floor(amount * 6.0 + 0.5) / 6.0;
}

float beams(float x, float y) {
    float drift = tickTime() * 0.15;
    float streak = noise(vec2(floor(x / 2.0) * 0.11 + drift, 3.0)) * 0.6
            + noise(vec2(x * 0.023 - drift * 0.5, 8.0)) * 0.4;
    streak = streak * streak * streak;
    float height = 18.0 + noise(vec2(x * 0.05 + drift * 0.3, 5.0)) * 60.0;
    return streak * exp(-max(y - HORIZON, 0.0) / height) * 2.2;
}

vec3 sky(ivec2 texel) {
    float above = max(float(texel.y) - HORIZON, 0.0) / (MENU_TEXELS - HORIZON);
    float glow = pow(1.0 - above, 3.0) + beams(float(texel.x), float(texel.y)) * menuOption_END_NEBULA;
    glow = floor(glow * SKY_STEPS + bayer(texel)) / SKY_STEPS;
    vec3 color = mix(ZENITH, HORIZON_GLOW, clamp(glow, 0.0, 1.0)) + vec3(0.12, 0.05, 0.2) * max(glow - 1.0, 0.0);
    ivec2 starCell = texel * 3 + ivec2(1);
    float twinkle = 0.6 + 0.4 * sin(tickTime() * 2.0 + hash(starCell + 5) * 40.0);
    return color + vec3(0.8, 0.75, 1.0) * step(0.995, hash(starCell)) * twinkle * 0.5 * (1.0 - above * 0.5);
}

vec3 endStone(ivec2 texel, float light) {
    vec3 stone = hash(texel) > 0.7 ? vec3(0.72, 0.71, 0.5) : vec3(0.86, 0.85, 0.62);
    return stone * light * 0.6 * menuOption_END_AMBIENT;
}

void main() {
    ivec2 texel = menuTexel();
    float x = float(texel.x);
    float y = float(texel.y);
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    vec3 scene = sky(texel);

    float across = (x / width - 0.5) * 2.0;
    float top = ISLAND_TOP + floor(noise(vec2(x * 0.06, 2.0)) * 5.0) - floor(across * across * 10.0);
    float thickness = max(1.0 - across * across, 0.0) * 34.0 + floor(noise(vec2(x * 0.15, 7.0)) * 6.0) - 6.0;
    bool isIsland = y < top && y > top - thickness;

    for (int i = 0; i < PILLARS; i++) {
        float seed = float(i);
        float center = floor(width * (0.18 + 0.16 * seed + (hash(vec2(seed, 1.0)) - 0.5) * 0.06));
        float halfWidth = 2.0 + floor(hash(vec2(seed, 2.0)) * 2.0);
        float height = ISLAND_TOP + 22.0 + floor(hash(vec2(seed, 3.0)) * 40.0);
        float depth = 0.4 + hash(vec2(seed, 4.0)) * 1.2;
        if (abs(x - center) <= halfWidth && y >= ISLAND_TOP - 4.0 && y < height) {
            bool isEdge = abs(x - center) == halfWidth;
            vec3 obsidian = (isEdge ? vec3(0.13, 0.08, 0.2) : vec3(0.06, 0.03, 0.09)) * menuOption_END_AMBIENT;
            scene = mix(obsidian, FOG_COLOR, fogAmount(depth));
        }
        ivec2 crystal = texel - ivec2(center, height + 2.0);
        if (abs(crystal.x) <= 1 && abs(crystal.y) <= 1) {
            float spin = mod(ticks() / 4.0 + seed, 4.0);
            bool isLit = (crystal.x + crystal.y + int(spin)) % 2 == 0;
            scene = isLit ? vec3(1.0, 0.7, 0.95) : vec3(0.6, 0.3, 0.7);
        }
    }

    if (isIsland) {
        float light = y > top - 2.0 ? 1.0 : 0.55 + 0.45 * (y - (top - thickness)) / max(thickness, 1.0);
        scene = mix(endStone(texel, light), FOG_COLOR, fogAmount(0.3));
    }

    for (int i = 0; i < MOTES; i++) {
        float seed = float(i);
        float rise = mod(ticks() * (0.15 + hash(vec2(seed, 5.0)) * 0.2) + hash(vec2(seed, 6.0)) * MENU_TEXELS,
                MENU_TEXELS);
        float sway = floor(sin(ticks() * 0.05 + seed * 2.1) * 2.0 + 0.5);
        ivec2 center = ivec2(floor(hash(vec2(seed, 7.0)) * width + sway), floor(rise));
        if (texel == center && menuOption_END_PARTICLES > 0.5) {
            vec3 mote = mix(vec3(1.0, 0.8, 1.0), vec3(0.75, 0.45, 0.95), rise / MENU_TEXELS);
            scene = mix(scene, mote, min(menuOption_END_PARTICLES_BRIGHTNESS, 1.0));
        }
    }
    color = vec4(scene, 1.0);
}

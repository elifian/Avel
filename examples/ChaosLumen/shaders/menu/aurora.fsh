#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_AURORA;
uniform float menuOption_AURORA_BRIGHTNESS;
uniform float menuOption_STARS;

const float CURTAIN_STEPS = 4.0;
const int AURORA_TYPES = 5;
const vec3 AURORA_TOP[AURORA_TYPES] = vec3[](vec3(7.0, 2.2, 12.0), vec3(3.0, 9.0, 6.0), vec3(14.0, 1.5, 2.5),
        vec3(4.0, 3.0, 14.0), vec3(12.0, 2.0, 9.0));
const vec3 AURORA_BOTTOM[AURORA_TYPES] = vec3[](vec3(6.0, 16.0, 12.0), vec3(3.0, 17.0, 7.0), vec3(9.0, 8.0, 3.0),
        vec3(2.0, 9.0, 16.0), vec3(4.0, 14.0, 8.0));
const float TICKS_PER_TYPE = 60.0;
const float BLEND_TICKS = 12.0;

vec3 auroraTint(float height) {
    float cycle = ticks() / TICKS_PER_TYPE;
    int current = int(floor(cycle)) % AURORA_TYPES;
    int next = (current + 1) % AURORA_TYPES;
    float blend = clamp((fract(cycle) * TICKS_PER_TYPE - (TICKS_PER_TYPE - BLEND_TICKS)) / BLEND_TICKS, 0.0, 1.0);
    blend = floor(blend * 4.0) / 4.0;
    vec3 top = mix(AURORA_TOP[current], AURORA_TOP[next], blend);
    vec3 bottom = mix(AURORA_BOTTOM[current], AURORA_BOTTOM[next], blend);
    return mix(bottom, top, height) / 16.0;
}
const float METEOR_TICKS = 120.0;

void main() {
    ivec2 texel = menuTexel();
    vec2 point = pixelCoord();
    float time = tickTime();
    vec3 light = vec3(0.0);
    if (menuOption_AURORA > 0.5) {
        float base = 0.52 + noise(vec2(point.x * 3.0 + time * 0.1, 0.0)) * 0.12;
        float top = base + 0.25 + noise(vec2(point.x * 5.0 - time * 0.05, 4.0)) * 0.12;
        float column = noise(vec2(float(texel.x) * 0.15 + time * 0.4, 9.0));
        float inside = step(base, point.y) * step(point.y, top);
        float fade = floor((1.0 - (point.y - base) / (top - base)) * CURTAIN_STEPS) / CURTAIN_STEPS;
        vec3 tint = auroraTint(1.0 - fade);
        float strength = floor(column * CURTAIN_STEPS) / CURTAIN_STEPS * 0.5 * menuOption_AURORA_BRIGHTNESS;
        light += tint * inside * fade * strength * (menuOption_AURORA > 1.5 ? 1.5 : 1.0);
    }
    float meteor = floor(ticks() / METEOR_TICKS);
    float age = mod(ticks(), METEOR_TICKS);
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    ivec2 head = ivec2(floor(hash(vec2(meteor, 1.0)) * width * 0.6 + width * 0.3 - age * 2.0),
            floor(MENU_TEXELS - 4.0 - age));
    ivec2 trail = texel - head;
    if (menuOption_STARS > 0.5 && age < 30.0 && trail.x == trail.y && trail.x >= 0 && trail.x < 8) {
        light += vec3(1.0) * (1.0 - float(trail.x) / 8.0);
    }
    color = vec4(light, 1.0);
}

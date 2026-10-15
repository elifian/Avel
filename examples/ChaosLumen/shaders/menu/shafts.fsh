#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_GODRAYS;
uniform float menuOption_GODRAY_STRENGTH;
uniform float menuOption_GODRAY_QUALITY;
uniform float menuOption_GODRAY_NOON;
uniform float menuOption_GODRAY_SUNSET;
uniform float menuOption_GODRAY_NIGHT;

float shafts(vec2 point, vec2 source, float seed) {
    vec2 offset = point - source;
    float angle = atan(offset.x, -offset.y);
    float beams = smoothstep(0.45, 0.75, fbm(vec2(angle * 9.0 + seed, tickTime() * 0.15)));
    float steps = 2.0 + menuOption_GODRAY_QUALITY * 2.0;
    return floor(beams * exp(-length(offset) * 1.4) * steps) / steps;
}

void main() {
    vec2 point = pixelCoord();
    float aspect = menuResolution.x / menuResolution.y;
    vec3 light = vec3(1.0, 0.55, 0.25) * shafts(point, vec2(aspect * 0.2, 1.1), 0.0) * menuOption_GODRAY_SUNSET
            + vec3(1.0, 0.92, 0.7) * shafts(point, vec2(aspect * 0.5, 1.1), 17.0) * menuOption_GODRAY_NOON
            + vec3(0.45, 0.55, 1.0) * shafts(point, vec2(aspect * 0.8, 1.1), 41.0) * menuOption_GODRAY_NIGHT;
    light *= menuOption_GODRAY_STRENGTH * menuOption_GODRAYS * 0.5;
    float dust = step(0.997, hash(vec2(menuTexel()) + vec2(0.0, floor(ticks() / 4.0)))) * step(0.01, length(light));
    color = vec4(light + dust * 0.6, 1.0);
}

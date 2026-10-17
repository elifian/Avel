#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_SHADOWS;
uniform float menuOption_SHADOW_RESOLUTION;
uniform float menuOption_SHADOW_DISTANCE;
uniform float menuOption_GODRAY_QUALITY;
uniform float menuOption_CLOUD_DISTANCE;
uniform float menuOption_REFLECTIONS;

const ivec2 CHART_SIZE = ivec2(120, 40);
const float CHART_MARGIN = 6.0;

void main() {
    ivec2 texel = menuTexel();
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    ivec2 origin = ivec2(floor(width - CHART_MARGIN) - float(CHART_SIZE.x), CHART_MARGIN);
    ivec2 local = texel - origin;
    if (any(lessThan(local, ivec2(0))) || any(greaterThanEqual(local, CHART_SIZE))) {
        color = vec4(0.0);
        return;
    }
    float frame = float(local.x) + floor(ticks() / 2.0);
    float shadows = menuOption_SHADOWS * menuOption_SHADOW_RESOLUTION / 4096.0 * menuOption_SHADOW_DISTANCE / 128.0;
    float cost = 0.45 + shadows * 0.45 + menuOption_GODRAY_QUALITY * 0.08 + menuOption_CLOUD_DISTANCE / 2000.0 * 0.15
            + menuOption_REFLECTIONS * 0.15;
    float height = min(floor((14.0 + noise(vec2(frame * 0.3, 0.0)) * 4.0) * cost), float(CHART_SIZE.y));
    float y = float(local.y);
    vec4 chart = vec4(vec3(0.0), 0.55);
    if (local.y == 16 || local.y == 32) {
        chart = vec4(vec3(1.0), 0.35);
    }
    if (y < height) {
        float load = height / float(CHART_SIZE.y);
        vec3 bar = load < 0.45 ? vec3(0.33, 1.0, 0.33) : load < 0.7 ? vec3(1.0, 1.0, 0.33) : vec3(1.0, 0.33, 0.33);
        chart = vec4(bar, 0.85);
    }
    color = chart;
}

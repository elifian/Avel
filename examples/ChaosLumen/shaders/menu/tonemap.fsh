#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_EXPOSURE;
uniform float menuOption_CONTRAST;
uniform float menuOption_SATURATION;
uniform float menuOption_VIBRANCE;

const ivec2 GRAPH_SIZE = ivec2(96, 64);
const float GRAPH_MARGIN = 8.0;
const int STRIP_HEIGHT = 3;
const float HUES = 12.0;

vec3 filmic(vec3 x) {
    vec3 mapped = clamp(x * (2.51 * x + 0.03) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
    return clamp((mapped - 0.5) * menuOption_CONTRAST + 0.5, 0.0, 1.0);
}

vec3 grade(vec3 color) {
    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
    float chroma = max(color.r, max(color.g, color.b)) - min(color.r, min(color.g, color.b));
    float vibrance = mix(1.0, menuOption_VIBRANCE, 1.0 - chroma);
    return clamp(mix(vec3(luma), color, menuOption_SATURATION * vibrance), 0.0, 1.0);
}

vec3 hue(float x) {
    float h = floor(x * HUES) / HUES;
    return clamp(abs(fract(h + vec3(0.0, 2.0, 1.0) / 3.0) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}

void main() {
    ivec2 texel = menuTexel();
    float width = MENU_TEXELS * menuResolution.x / menuResolution.y;
    ivec2 origin = ivec2(floor(width - GRAPH_MARGIN) - float(GRAPH_SIZE.x), GRAPH_MARGIN + 14.0);
    ivec2 local = texel - origin;
    float sweep = menuOption_EXPOSURE;
    if (local.y < -1 && local.y >= -1 - 3 * (STRIP_HEIGHT + 1) && local.x >= 0 && local.x < GRAPH_SIZE.x) {
        int strip = (-2 - local.y) / (STRIP_HEIGHT + 1);
        if ((-2 - local.y) % (STRIP_HEIGHT + 1) == STRIP_HEIGHT) {
            color = vec4(0.0);
            return;
        }
        float x = float(local.x) / float(GRAPH_SIZE.x);
        vec3 shown;
        if (strip == 0) {
            shown = grade(filmic(vec3(1.0, 0.75, 0.5) * floor(x * 16.0) / 15.0 * 3.0 * sweep));
        } else if (strip == 1) {
            shown = grade(hue(x) * 0.85);
        } else {
            shown = grade(mix(vec3(0.55), hue(x), 0.3));
        }
        color = vec4(shown, 0.95);
        return;
    }
    if (any(lessThan(local, ivec2(0))) || any(greaterThanEqual(local, GRAPH_SIZE))) {
        color = vec4(0.0);
        return;
    }
    vec4 graph = vec4(vec3(0.0), 0.55);
    if (local.x % 16 == 0 || local.y % 16 == 0) {
        graph = vec4(vec3(1.0), 0.15);
    }
    float stimulus = float(local.x) / float(GRAPH_SIZE.x) * 4.0;
    float curve = filmic(vec3(stimulus * sweep)).r * float(GRAPH_SIZE.y - 1);
    float previous = filmic(vec3((float(local.x) - 1.0) / float(GRAPH_SIZE.x) * 4.0 * sweep)).r
            * float(GRAPH_SIZE.y - 1);
    float y = float(local.y);
    if (y >= floor(min(curve, previous)) && y <= floor(max(curve, previous))) {
        graph = vec4(menuAccent.rgb, 1.0);
    } else if (local.y == int(min(stimulus / 4.0, 1.0) * float(GRAPH_SIZE.y - 1))) {
        graph = vec4(vec3(0.6), 0.6);
    }
    color = graph;
}

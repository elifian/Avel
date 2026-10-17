#version 410 core

#include "correction.glsl"

const float BRIGHTNESS_KNEE = 0.6;
const float CONTRAST_WEIGHT = 0.6;
const float LUMINANCE_WEIGHT = 0.5;
const float RED_DESATURATION_START = 0.7;
const float SATURATED_RED = 0.8;

uniform sampler2D frameSource;
uniform sampler2D mitigation;
uniform int limitsFlashes;
uniform float brightnessLimit;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

vec3 mitigateFlashes(vec3 linear) {
    vec2 state = texelFetch(mitigation, ivec2(0), 0).rg;
    float adapting = state.r;
    float strength = state.g;
    float sum = linear.r + linear.g + linear.b;
    float redness = sum > 0.0 ? smoothstep(RED_DESATURATION_START, SATURATED_RED, linear.r / sum) : 0.0;
    linear = mix(linear, vec3(dot(linear, COLOR_LUMA)), strength * redness);
    float contrast = 1.0 - strength * CONTRAST_WEIGHT;
    float level = 1.0 - strength * LUMINANCE_WEIGHT;
    return adapting * (1.0 - contrast) * level + linear * contrast * level;
}

vec3 limitBrightness(vec3 linear) {
    float cap = colorToLinear(vec3(brightnessLimit)).r;
    float knee = cap * BRIGHTNESS_KNEE;
    float luminance = dot(linear, COLOR_LUMA);
    if (luminance <= knee) {
        return linear;
    }
    float range = cap - knee;
    float compressed = knee + range * (1.0 - exp(-(luminance - knee) / range));
    return linear * (compressed / luminance);
}

void main() {
    vec4 source = texelFetch(frameSource, ivec2(gl_FragCoord.xy), 0);
    vec3 linear = colorToLinear(source.rgb);
    if (limitsFlashes != 0) {
        linear = mitigateFlashes(linear);
    }
    if (brightnessLimit < 1.0) {
        linear = limitBrightness(linear);
    }
    color = vec4(colorToEncoded(linear), source.a);
}

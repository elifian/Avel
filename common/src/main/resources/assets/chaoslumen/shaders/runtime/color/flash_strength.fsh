#version 410 core

#include "correction.glsl"

const int SAMPLES_PER_SIDE = 16;
const float ADAPTING_SECONDS = 2.0;
const float RELEASE_SECONDS = 2.0;
const float ENGAGE_TRANSITIONS = 3.5;
const float FULL_TRANSITIONS = 6.0;

uniform sampler2D frameSource;
uniform sampler2D countState;
uniform sampler2D previousMitigation;
uniform float frameSeconds;
uniform int hasHistory;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 mitigation;

void main() {
    vec2 frameSize = vec2(textureSize(frameSource, 0));
    float luminance = 0.0;
    for (int y = 0; y < SAMPLES_PER_SIDE; y++) {
        for (int x = 0; x < SAMPLES_PER_SIDE; x++) {
            vec2 uv = (vec2(x, y) + 0.5) / float(SAMPLES_PER_SIDE);
            luminance += dot(colorToLinear(texelFetch(frameSource, ivec2(uv * frameSize), 0).rgb), COLOR_LUMA);
        }
    }
    luminance /= float(SAMPLES_PER_SIDE * SAMPLES_PER_SIDE);
    float transitions = texelFetch(countState, ivec2(0), 0).b;
    float target = clamp((transitions - ENGAGE_TRANSITIONS) / (FULL_TRANSITIONS - ENGAGE_TRANSITIONS), 0.0, 1.0);
    if (hasHistory == 0) {
        mitigation = vec4(luminance, target, 0.0, 1.0);
        return;
    }
    vec4 previous = texelFetch(previousMitigation, ivec2(0), 0);
    float adapting = mix(previous.r, luminance, 1.0 - exp(-frameSeconds / ADAPTING_SECONDS));
    float strength = target >= previous.g ? target
            : mix(previous.g, target, 1.0 - exp(-frameSeconds / RELEASE_SECONDS));
    mitigation = vec4(adapting, strength, 0.0, 1.0);
}

#version 410 core

#include "correction.glsl"

const int SAMPLES_PER_SIDE = 32;
const float TRANSITION_LUMINANCE = 0.1;
const float DARKER_STATE_LIMIT = 0.8;
const float SATURATED_RED = 0.8;
const float RED_AREA_ON = 0.25;
const float RED_AREA_OFF = 0.1;
const float COUNT_SECONDS = 1.0;

uniform sampler2D frameSource;
uniform sampler2D previousCount;
uniform float frameSeconds;
uniform int hasHistory;
uniform int isCameraSettled;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 countState;

void main() {
    vec2 frameSize = vec2(textureSize(frameSource, 0));
    float luminance = 0.0;
    float redArea = 0.0;
    for (int y = 0; y < SAMPLES_PER_SIDE; y++) {
        for (int x = 0; x < SAMPLES_PER_SIDE; x++) {
            vec2 uv = (vec2(x, y) + 0.5) / float(SAMPLES_PER_SIDE);
            vec3 linear = colorToLinear(texelFetch(frameSource, ivec2(uv * frameSize), 0).rgb);
            luminance += dot(linear, COLOR_LUMA);
            float sum = linear.r + linear.g + linear.b;
            redArea += sum > 0.0 && linear.r / sum >= SATURATED_RED ? 1.0 : 0.0;
        }
    }
    float samples = float(SAMPLES_PER_SIDE * SAMPLES_PER_SIDE);
    luminance /= samples;
    redArea /= samples;
    bool isRed = redArea > RED_AREA_ON;
    vec4 previous = texelFetch(previousCount, ivec2(0), 0);
    float transitions = hasHistory == 0 ? 0.0 : previous.b * exp(-frameSeconds / COUNT_SECONDS);
    if (hasHistory == 0 || isCameraSettled == 0) {
        countState = vec4(luminance, 1.0, transitions, isRed ? 1.0 : 0.0);
        return;
    }
    float extreme = previous.r;
    float direction = previous.g;
    if (direction > 0.0) {
        if (luminance > extreme) {
            extreme = luminance;
        } else if (extreme - luminance >= TRANSITION_LUMINANCE && luminance < DARKER_STATE_LIMIT) {
            transitions += 1.0;
            direction = -1.0;
            extreme = luminance;
        }
    } else if (luminance < extreme) {
        extreme = luminance;
    } else if (luminance - extreme >= TRANSITION_LUMINANCE && extreme < DARKER_STATE_LIMIT) {
        transitions += 1.0;
        direction = 1.0;
        extreme = luminance;
    }
    bool wasRed = previous.a > 0.5;
    if (wasRed && redArea < RED_AREA_OFF || !wasRed && isRed) {
        transitions += 1.0;
        wasRed = !wasRed;
    }
    countState = vec4(extreme, direction, transitions, wasRed ? 1.0 : 0.0);
}

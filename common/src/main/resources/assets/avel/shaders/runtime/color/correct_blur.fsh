#version 410 core

// Averages only across what the observer cannot tell apart, so visible edges get no halo.
const float SEEN_RANGE = 0.3;

uniform sampler2D colorBlurLost;
uniform sampler2D colorBlurSeen;
uniform sampler2D colorBlurProducts;
uniform ivec2 colorBlurDirection;
uniform float colorBlurSigma;

layout(location = 0) out vec4 lostOut;
layout(location = 1) out vec4 seenOut;
layout(location = 2) out vec4 productsOut;

void main() {
    ivec2 size = textureSize(colorBlurSeen, 0);
    ivec2 center = ivec2(gl_FragCoord.xy);
    vec3 centerSeen = texelFetch(colorBlurSeen, center, 0).rgb;
    int radius = int(ceil(2.0 * colorBlurSigma));
    float spatial = -0.5 / (colorBlurSigma * colorBlurSigma);
    float range = -1.0 / (SEEN_RANGE * SEEN_RANGE);
    vec2 lostSum = vec2(0.0);
    vec3 seenSum = vec3(0.0);
    vec4 productsSum = vec4(0.0);
    float weightSum = 0.0;
    for (int offset = -radius; offset <= radius; offset++) {
        ivec2 texel = clamp(center + colorBlurDirection * offset, ivec2(0), size - 1);
        vec3 seen = texelFetch(colorBlurSeen, texel, 0).rgb;
        vec3 difference = seen - centerSeen;
        float weight = exp(spatial * float(offset * offset) + range * dot(difference, difference));
        lostSum += weight * texelFetch(colorBlurLost, texel, 0).rg;
        seenSum += weight * seen;
        productsSum += weight * texelFetch(colorBlurProducts, texel, 0);
        weightSum += weight;
    }
    lostOut = vec4(lostSum / weightSum, 0.0, 1.0);
    seenOut = vec4(seenSum / weightSum, 1.0);
    productsOut = productsSum / weightSum;
}

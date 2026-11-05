#version 410 core

#include "correction.glsl"

uniform sampler2D colorSource;

layout(location = 0) out vec4 lostOut;
layout(location = 1) out vec4 seenOut;
layout(location = 2) out vec4 productsOut;

void main() {
    ivec2 sourceSize = textureSize(colorSource, 0);
    ivec2 corner = ivec2(gl_FragCoord.xy) * 2;
    vec2 lostSum = vec2(0.0);
    vec3 seenSum = vec3(0.0);
    vec4 productsSum = vec4(0.0);
    for (int y = 0; y < 2; y++) {
        for (int x = 0; x < 2; x++) {
            vec3 linear = colorToLinear(texelFetch(colorSource, min(corner + ivec2(x, y), sourceSize - 1), 0).rgb);
            vec2 lost;
            vec3 seen = colorSeen(linear, lost);
            seenSum += seen;
            lostSum += lost;
            productsSum += colorProducts(lost, seen);
        }
    }
    lostOut = vec4(lostSum * 0.25, 0.0, 1.0);
    seenOut = vec4(seenSum * 0.25, 1.0);
    productsOut = productsSum * 0.25;
}

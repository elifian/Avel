#version 410 core

#include "correction.glsl"

uniform sampler2D colorSource;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

void main() {
    vec4 source = texelFetch(colorSource, ivec2(gl_FragCoord.xy), 0);
    color = vec4(colorToEncoded(colorCorrect(colorToLinear(source.rgb))), source.a);
}

#version 410 core

#include "correction.glsl"

uniform sampler2D colorSource;
uniform sampler2D colorMeanLost;
uniform sampler2D colorMeanSeen;
uniform sampler2D colorMeanProducts;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

void main() {
    vec4 source = texelFetch(colorSource, ivec2(gl_FragCoord.xy), 0);
    vec3 linear = colorToLinear(source.rgb);
    vec2 lost;
    colorSeen(linear, lost);
    vec2 meanLost = texture(colorMeanLost, texcoord).rg;
    vec4 signs = colorVisibleSigns(meanLost, texture(colorMeanSeen, texcoord).rgb, texture(colorMeanProducts, texcoord));
    color = vec4(colorToEncoded(colorCorrect(linear, lost - meanLost, signs)), source.a);
}

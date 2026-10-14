#version 410 core

const int BLEND_ADD = 1;
const int BLEND_MULTIPLY = 2;

uniform sampler2D menuSource;
uniform bool menuSampled;
uniform vec4 menuTop;
uniform vec4 menuBottom;
uniform vec4 menuUv;
uniform float menuOpacity;
uniform int menuBlend;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

void main() {
    vec4 layer = mix(menuBottom, menuTop, texcoord.y);
    if (menuSampled) {
        layer *= texture(menuSource, texcoord * menuUv.xy + menuUv.zw);
    }
    float weight = layer.a * menuOpacity;
    if (menuBlend == BLEND_ADD) {
        color = vec4(layer.rgb * weight, 0.0);
    } else if (menuBlend == BLEND_MULTIPLY) {
        color = vec4(mix(vec3(1.0), layer.rgb, weight), 1.0);
    } else {
        color = vec4(layer.rgb, weight);
    }
}

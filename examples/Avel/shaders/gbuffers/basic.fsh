#version 450 core

#include "/lib/common.glsl"

in vec4 tint;

layout(location = 0) out vec4 color;

void main() {
    color = vec4(avel_toLinear(tint.rgb), tint.a);
}

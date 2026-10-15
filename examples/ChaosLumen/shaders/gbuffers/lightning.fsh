#version 450 core

#include "/lib/sky.glsl"

in vec4 tint;

layout(location = 0) out vec4 color;

void main() {
    float glow = lumenFlashProtection == 1 ? 3.0 : 12.0;
    color = vec4(lumen_toLinear(tint.rgb) * glow, tint.a);
}

#version 330 compatibility

#include "/lib/common.glsl"

in vec4 tint;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = vec4(lumen_toLinear(tint.rgb), tint.a);
}

#version 450 core

#include "/lib/common.glsl"

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;

vec3 brightPart(vec3 rgb) {
    return rgb * smoothstep(1.2, 3.5, lumen_luminance(rgb));
}

void main() {
    color = texture(sceneTex, texcoord);
    vec3 glow = vec3(0.0);
    for (int level = 2; level <= 6; level++) {
        glow += brightPart(textureLod(sceneTex, texcoord, float(level)).rgb);
    }
    color.rgb += glow * (BLOOM_STRENGTH / 5.0);
}

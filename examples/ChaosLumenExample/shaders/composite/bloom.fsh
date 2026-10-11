#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform sampler2D colortex0;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

vec3 brightPart(vec3 rgb) {
    return rgb * smoothstep(1.2, 3.5, lumen_luminance(rgb));
}

void main() {
    color = texture(colortex0, texcoord);
#ifdef BLOOM
    vec3 glow = vec3(0.0);
    for (int level = 2; level <= 6; level++) {
        glow += brightPart(textureLod(colortex0, texcoord, float(level)).rgb);
    }
    color.rgb += glow * (BLOOM_STRENGTH / 5.0);
#endif
}

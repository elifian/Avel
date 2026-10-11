#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/sky.glsl"

uniform sampler2D gtexture;
uniform int renderStage;

in vec2 texcoord;
in vec4 tint;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    vec3 linear = lumen_toLinear(albedo.rgb);
    float clear = 1.0 - rainStrength * 0.9;
    if (renderStage == MC_RENDER_STAGE_SUN) {
        linear *= sunColor() * 1.6 * clear;
    } else if (renderStage == MC_RENDER_STAGE_MOON) {
        linear *= vec3(0.85, 0.92, 1.1) * 1.4 * clear;
    }
    color = vec4(linear, albedo.a);
}

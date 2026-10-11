#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/sky.glsl"

uniform int renderStage;

in vec4 tint;
in vec3 viewPosition;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    if (renderStage == MC_RENDER_STAGE_STARS) {
        if (!lumen_drawsElement(LUMEN_ELEMENT_STARS)) {
            color = tint;
            return;
        }
#ifdef STARS
        float twinkle = 0.7 + 0.3 * sin(frameTimeCounter * 3.0 + dot(gl_FragCoord.xy, vec2(0.37, 0.71)));
        color = vec4(lumen_toLinear(tint.rgb) * 1.5 * STAR_BRIGHTNESS * twinkle * (1.0 - lumen_daylight()) * (1.0 - rainStrength), tint.a);
        return;
#else
        discard;
#endif
    }
    if (renderStage == MC_RENDER_STAGE_SUNSET) {
        discard;
    }
    vec3 viewDir = normalize(viewPosition);
    vec3 worldDir = mat3(gbufferModelViewInverse) * viewDir;
    color = vec4(skyRadiance(viewDir) + aurora(worldDir, lumen_hash12(gl_FragCoord.xy + frameTimeCounter)), 1.0);
}

#ifndef LUMEN_SPACE
#define LUMEN_SPACE

#include "/lumen/uniforms.glsl"

vec3 lumen_toView(vec2 uv, float depth) {
    vec4 view = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return view.xyz / view.w;
}

vec3 lumen_toScreen(vec3 view) {
    vec4 clip = gbufferProjection * vec4(view, 1.0);
    return clip.xyz / clip.w * 0.5 + 0.5;
}

vec3 lumen_toWorld(vec3 viewPosition) {
    return (gbufferModelViewInverse * vec4(viewPosition, 1.0)).xyz + cameraPosition;
}

vec3 lumen_pixelSnap(vec3 world, vec3 normal) {
    return (floor((world - normal * 0.01) * 16.0) + 0.5) / 16.0;
}

#endif

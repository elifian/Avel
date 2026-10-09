#ifndef LUMEN_SHADOW
#define LUMEN_SHADOW

#include "/lumen/uniforms.glsl"

vec3 lumen_distortShadow(vec3 position, float distortion) {
    float factor = length(position.xy) * distortion + (1.0 - distortion);
    return vec3(position.xy / factor, position.z * 0.25);
}

float lumen_interleavedNoise(float noise) {
    return fract(noise + 0.618034 * float(frameCounter % 3600));
}

float lumen_screenNoise(vec2 fragCoord) {
    return lumen_interleavedNoise(fract(52.9829189 * fract(dot(fragCoord, vec2(0.06711056, 0.00583715)))));
}

#endif

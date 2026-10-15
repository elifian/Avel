#version 410 core

#include "/menu/common.glsl"

const float BANDS = 10.0;

void main() {
    vec2 point = pixelCoord();
    float height = floor(texcoord.y * BANDS) / BANDS;
    float shimmer = step(0.5, noise(vec2(point.x * 20.0 + floor(ticks() / 8.0), height * 30.0))) * 0.03;
    vec3 zenith = vec3(0.1, 0.2, 0.45);
    vec3 horizon = vec3(0.95, 0.6, 0.35);
    vec3 scattering = mix(horizon, zenith, pow(height, 0.6));
    color = vec4(scattering + shimmer, (1.0 - height) * 0.45 + 0.1);
}

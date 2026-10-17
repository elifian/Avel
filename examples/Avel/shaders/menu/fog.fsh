#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_FOG_DENSITY;
uniform float menuOption_FOG_ALTITUDE;

const vec3 FOG_COLOR = vec3(0.62, 0.68, 0.76);

void main() {
    ivec2 texel = menuTexel();
    float drift = floor(ticks() / 4.0);
    vec2 bank = vec2((float(texel.x) + drift) * 0.035, float(texel.y) * 0.11);
    float density = noise(bank) * 0.65 + noise(bank * 2.0 + 13.0) * 0.35;
    density = density * (1.1 - texcoord.y * 1.2 / menuOption_FOG_ALTITUDE) - 0.15;
    float threshold = bayer(texel);
    float layer = step(threshold, fract(density * 3.0)) + floor(density * 3.0);
    color = vec4(FOG_COLOR, clamp(layer, 0.0, 3.0) / 3.0 * min(0.45 * menuOption_FOG_DENSITY, 0.9));
}

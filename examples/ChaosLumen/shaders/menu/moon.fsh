#version 410 core

#include "/menu/common.glsl"
#include "/menu/celestial.glsl"

uniform float menuOption_LIGHT_NIGHT_R;
uniform float menuOption_LIGHT_NIGHT_G;
uniform float menuOption_LIGHT_NIGHT_B;
uniform float menuOption_LIGHT_NIGHT_I;

const float MOON_SIZE = 0.18;

void main() {
    vec2 point = aspectCoord();
    vec2 center = vec2(menuResolution.x / menuResolution.y - 0.35, 0.45);
    vec3 night = vec3(menuOption_LIGHT_NIGHT_R, menuOption_LIGHT_NIGHT_G, menuOption_LIGHT_NIGHT_B)
            * menuOption_LIGHT_NIGHT_I;
    vec4 moon = moonTexel(point, center, MOON_SIZE);
    moon.rgb *= night;
    vec3 glow = vec3(0.4, 0.52, 0.85) * night * halo(point, center, MOON_SIZE) * 0.5;
    color = vec4(moon.rgb * moon.a + glow * (1.0 - moon.a), max(moon.a, length(glow) * 2.0));
}

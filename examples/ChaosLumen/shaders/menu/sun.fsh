#version 410 core

#include "/menu/common.glsl"
#include "/menu/celestial.glsl"

uniform float menuOption_LIGHT_NOON_R;
uniform float menuOption_LIGHT_NOON_G;
uniform float menuOption_LIGHT_NOON_B;
uniform float menuOption_LIGHT_NOON_I;

const float SUN_SIZE = 0.2;

void main() {
    vec2 point = aspectCoord();
    vec2 center = vec2(menuResolution.x / menuResolution.y * 0.72, 0.78);
    vec3 sunColor = vec3(1.0, 0.88, 0.74)
            * vec3(menuOption_LIGHT_NOON_R, menuOption_LIGHT_NOON_G, menuOption_LIGHT_NOON_B)
            * menuOption_LIGHT_NOON_I;
    vec4 sun = sunTexel(point, center, SUN_SIZE, sunColor);
    vec3 glow = sunColor * halo(point, center, SUN_SIZE) * 0.6;
    color = vec4(sun.rgb * sun.a + glow, 1.0);
}

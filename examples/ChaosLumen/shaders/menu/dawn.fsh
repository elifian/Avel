#version 410 core

#include "/menu/common.glsl"
#include "/menu/celestial.glsl"

uniform float menuOption_LIGHT_MORNING_R;
uniform float menuOption_LIGHT_MORNING_G;
uniform float menuOption_LIGHT_MORNING_B;
uniform float menuOption_LIGHT_MORNING_I;

const float SUN_SIZE = 0.24;

void main() {
    vec2 point = aspectCoord();
    vec2 center = vec2(menuResolution.x / menuResolution.y * 0.5, 0.06);
    vec3 sunsetColor = vec3(1.0, 0.58, 0.24)
            * vec3(menuOption_LIGHT_MORNING_R, menuOption_LIGHT_MORNING_G, menuOption_LIGHT_MORNING_B)
            * menuOption_LIGHT_MORNING_I;
    vec4 sun = sunTexel(point, center, SUN_SIZE, sunsetColor);
    vec3 glow = vec3(0.62, 0.38, 0.24) * exp(-texcoord.y * 3.5) * 0.5
            + sunsetColor * halo(point, center, SUN_SIZE) * 0.8;
    color = vec4(sun.rgb * sun.a + glow, 1.0);
}

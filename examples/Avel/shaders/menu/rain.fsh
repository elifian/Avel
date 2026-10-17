#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_LIGHT_RAIN_R;
uniform float menuOption_LIGHT_RAIN_G;
uniform float menuOption_LIGHT_RAIN_B;
uniform float menuOption_LIGHT_RAIN_I;
uniform float menuOption_ATM_RAIN_R;
uniform float menuOption_ATM_RAIN_G;
uniform float menuOption_ATM_RAIN_B;
uniform float menuOption_ATM_RAIN_I;

const vec3 RAIN = vec3(0.55, 0.65, 0.85);

void main() {
    ivec2 texel = menuTexel();
    float rain = 0.0;
    for (int i = 0; i < 2; i++) {
        float layer = float(i);
        float column = float(texel.x);
        if (hash(vec2(column, layer + 4.0)) < 0.85) {
            continue;
        }
        float fall = float(texel.y) + ticks() * (3.0 + layer * 2.0) + hash(vec2(column, layer)) * 64.0;
        rain = max(rain, step(mod(fall, 48.0 + layer * 17.0), 3.0 + layer * 2.0) * (0.45 + layer * 0.25));
    }
    float flash = step(0.993, hash(vec2(floor(ticks() / 3.0)))) * 0.3;
    vec3 light = vec3(menuOption_LIGHT_RAIN_R, menuOption_LIGHT_RAIN_G, menuOption_LIGHT_RAIN_B)
            * menuOption_LIGHT_RAIN_I;
    vec3 sky = vec3(menuOption_ATM_RAIN_R, menuOption_ATM_RAIN_G, menuOption_ATM_RAIN_B) * menuOption_ATM_RAIN_I;
    vec3 gloom = vec3(0.08, 0.09, 0.11) * sky;
    color = vec4(mix(gloom, RAIN * light, rain) + flash, 0.35 + rain * 0.35 + flash);
}

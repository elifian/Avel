#version 120

uniform sampler2D lumen_screen;
uniform float example_thermal_Strength;

varying vec2 texcoord;

const vec3 LUMINANCE_WEIGHTS = vec3(0.2126, 0.7152, 0.0722);
const vec3 COLD = vec3(0.02, 0.0, 0.12);
const vec3 COOL = vec3(0.35, 0.0, 0.6);
const vec3 WARM = vec3(0.9, 0.1, 0.15);
const vec3 HOT = vec3(1.0, 0.75, 0.0);
const vec3 WHITE_HOT = vec3(1.0, 1.0, 0.9);
const float PALETTE_STEPS = 4.0;
const float HEAT_CONTRAST = 1.4;

vec3 heatPalette(float heat) {
    float position = clamp(heat, 0.0, 1.0) * PALETTE_STEPS;
    if (position < 1.0) {
        return mix(COLD, COOL, position);
    }
    if (position < 2.0) {
        return mix(COOL, WARM, position - 1.0);
    }
    if (position < 3.0) {
        return mix(WARM, HOT, position - 2.0);
    }
    return mix(HOT, WHITE_HOT, position - 3.0);
}

void main() {
    vec3 color = texture2D(lumen_screen, texcoord).rgb;
    float heat = pow(dot(color, LUMINANCE_WEIGHTS), HEAT_CONTRAST);
    gl_FragData[0] = vec4(mix(color, heatPalette(heat), example_thermal_Strength), 1.0);
}

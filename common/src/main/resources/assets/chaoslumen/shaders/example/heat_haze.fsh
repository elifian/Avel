#version 120

uniform sampler2D lumen_screen;
uniform float frameTimeCounter;
uniform float example_heat_haze_Strength;

varying vec2 texcoord;

const float MAX_OFFSET = 0.006;
const float RISING_SPEED = 2.5;
const vec2 RIPPLE_FREQUENCY = vec2(37.0, 61.0);
const float HAZE_FADES_ABOVE = 0.9;
const float HAZE_FULL_BELOW = 0.25;

vec2 rippleAt(vec2 position, float time) {
    float horizontal = sin(position.y * RIPPLE_FREQUENCY.y - time * RISING_SPEED + sin(position.x * 23.0));
    float vertical = cos(position.x * RIPPLE_FREQUENCY.x + time + sin(position.y * 29.0));
    return vec2(horizontal, vertical);
}

void main() {
    float lowerScreenWeight = smoothstep(HAZE_FADES_ABOVE, HAZE_FULL_BELOW, texcoord.y);
    vec2 offset = rippleAt(texcoord, frameTimeCounter) * MAX_OFFSET * example_heat_haze_Strength * lowerScreenWeight;
    gl_FragData[0] = vec4(texture2D(lumen_screen, texcoord + offset).rgb, 1.0);
}

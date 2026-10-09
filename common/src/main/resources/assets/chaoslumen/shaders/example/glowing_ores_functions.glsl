const float EXAMPLE_ORES_PULSE_SPEED = 2.5;
const float EXAMPLE_ORES_GREY_SATURATION = 0.25;
const float EXAMPLE_ORES_MINERAL_SATURATION = 0.45;
const float EXAMPLE_ORES_GLOW_BRIGHTNESS = 1.5;
const float EXAMPLE_ORES_DARKEST_CHANNEL = 0.001;

float example_ores_pulse() {
    return 0.65 + 0.35 * sin(frameTimeCounter * EXAMPLE_ORES_PULSE_SPEED);
}

float example_ores_brightestChannel(vec3 color) {
    return max(max(color.r, color.g), max(color.b, EXAMPLE_ORES_DARKEST_CHANNEL));
}

float example_ores_mineralWeight(vec3 texel) {
    float brightest = example_ores_brightestChannel(texel);
    float darkest = min(texel.r, min(texel.g, texel.b));
    float saturation = (brightest - darkest) / brightest;
    return smoothstep(EXAMPLE_ORES_GREY_SATURATION, EXAMPLE_ORES_MINERAL_SATURATION, saturation);
}

vec3 example_ores_mineralGlow(vec3 texel) {
    return texel / example_ores_brightestChannel(texel) * EXAMPLE_ORES_GLOW_BRIGHTNESS;
}

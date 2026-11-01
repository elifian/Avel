const float CHAOSLIB_DARKEST_LUMINANCE = 1.0e-3;
const float CHAOSLIB_EFFECT_GAMMA = 2.2;

float chaoslib_luminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

vec3 chaoslib_toLinear(vec3 displayColor) {
    return pow(max(displayColor, 0.0), vec3(CHAOSLIB_EFFECT_GAMMA));
}

const float CHAOSLIB_DARKEST_LUMINANCE = 1.0e-3;

float chaoslib_luminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

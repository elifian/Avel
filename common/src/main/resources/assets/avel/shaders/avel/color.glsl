#ifndef AVEL_COLOR
#define AVEL_COLOR

vec3 avel_toLinear(vec3 color) {
    return pow(max(color, 0.0), vec3(2.2));
}

float avel_luminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

#endif

#ifndef AVEL_SKY
#define AVEL_SKY

#include "/avel/uniforms.glsl"

float avel_sunHeight() {
    return dot(normalize(sunPosition), normalize(upPosition));
}

float avel_daylight() {
    return smoothstep(-0.1, 0.12, avel_sunHeight());
}

float avel_sunsetAmount() {
    float height = avel_sunHeight();
    return smoothstep(-0.22, 0.0, height) * (1.0 - smoothstep(0.0, 0.35, height));
}

float avel_moonBrightness() {
    return 0.25 + 0.75 * abs(float(moonPhase) - 4.0) / 4.0;
}

float avel_caveFactor() {
    return 1.0 - clamp(float(eyeBrightnessSmooth.y) / 240.0, 0.0, 1.0);
}

#endif

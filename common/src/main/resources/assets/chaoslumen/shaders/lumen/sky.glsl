#ifndef LUMEN_SKY
#define LUMEN_SKY

#include "/lumen/uniforms.glsl"

float lumen_sunHeight() {
    return dot(normalize(sunPosition), normalize(upPosition));
}

float lumen_daylight() {
    return smoothstep(-0.1, 0.12, lumen_sunHeight());
}

float lumen_sunsetAmount() {
    float height = lumen_sunHeight();
    return smoothstep(-0.22, 0.0, height) * (1.0 - smoothstep(0.0, 0.35, height));
}

float lumen_moonBrightness() {
    return 0.25 + 0.75 * abs(float(moonPhase) - 4.0) / 4.0;
}

float lumen_caveFactor() {
    return 1.0 - clamp(float(eyeBrightnessSmooth.y) / 240.0, 0.0, 1.0);
}

#endif

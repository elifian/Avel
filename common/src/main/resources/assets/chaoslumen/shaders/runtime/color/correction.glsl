const vec3 COLOR_LUMA = vec3(0.2126, 0.7152, 0.0722);
const float COLOR_CARRIER_GAIN = 0.7;
const float COLOR_LIGHTNESS_GAIN = 0.8;
const float COLOR_DARK_FLOOR = 0.05;
const int COLOR_LIGHTNESS_BIT = 1;
const int COLOR_CARRIER_BIT = 2;

uniform vec3 colorSimulationRow0;
uniform vec3 colorSimulationRow1;
uniform vec3 colorSimulationRow2;
uniform vec3 colorLostAxis;
uniform vec3 colorCarrierAxis;
uniform float colorStrength;
uniform int colorMethod;

vec3 colorToLinear(vec3 encoded) {
    vec3 low = encoded / 12.92;
    vec3 high = pow((encoded + 0.055) / 1.055, vec3(2.4));
    return mix(low, high, step(vec3(0.04045), encoded));
}

vec3 colorToEncoded(vec3 linear) {
    vec3 low = linear * 12.92;
    vec3 high = 1.055 * pow(linear, vec3(1.0 / 2.4)) - 0.055;
    return mix(low, high, step(vec3(0.0031308), linear));
}

vec3 colorSimulate(vec3 linear) {
    return vec3(dot(colorSimulationRow0, linear), dot(colorSimulationRow1, linear),
            dot(colorSimulationRow2, linear));
}

vec3 colorFitDisplay(vec3 linear, float targetLuma) {
    linear = max(linear, vec3(0.0));
    float peak = max(linear.r, max(linear.g, linear.b));
    if (peak <= 1.0) {
        return linear;
    }
    vec3 hue = linear / peak;
    float hueLuma = dot(hue, COLOR_LUMA);
    float whiten = clamp((min(targetLuma, 1.0) - hueLuma) / max(1.0 - hueLuma, 1e-4), 0.0, 1.0);
    return mix(hue, vec3(1.0), whiten);
}

vec3 colorCorrect(vec3 linear) {
    float lost = dot(linear - colorSimulate(linear), colorLostAxis);
    vec3 corrected = linear;
    if ((colorMethod & COLOR_CARRIER_BIT) != 0) {
        corrected += colorStrength * COLOR_CARRIER_GAIN * lost * colorCarrierAxis;
    }
    if ((colorMethod & COLOR_LIGHTNESS_BIT) != 0) {
        float peak = max(linear.r, max(linear.g, linear.b));
        corrected *= exp(colorStrength * COLOR_LIGHTNESS_GAIN * lost / (peak + COLOR_DARK_FLOOR));
    }
    return colorFitDisplay(corrected, dot(max(corrected, vec3(0.0)), COLOR_LUMA));
}

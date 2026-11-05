const vec3 COLOR_LUMA = vec3(0.2126, 0.7152, 0.0722);
const float COLOR_DARK_FLOOR = 0.05;
const float COLOR_SIGN_RANGE = 1e-4;

uniform vec3 colorRedGreenRow0;
uniform vec3 colorRedGreenRow1;
uniform vec3 colorRedGreenRow2;
uniform vec3 colorBlueSideRow0;
uniform vec3 colorBlueSideRow1;
uniform vec3 colorBlueSideRow2;
uniform vec3 colorRedSideRow0;
uniform vec3 colorRedSideRow1;
uniform vec3 colorRedSideRow2;
uniform vec3 colorTritanSplit;
uniform float colorCombinedLoss;
uniform vec3 colorRedGreenLost;
uniform vec3 colorRedGreenCarrier;
uniform vec3 colorBlueYellowLost;
uniform vec3 colorBlueYellowCarrier;
uniform vec2 colorCarrierGains;
uniform vec2 colorLightnessGains;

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

vec3 colorSimulateRedGreen(vec3 linear) {
    return vec3(dot(colorRedGreenRow0, linear), dot(colorRedGreenRow1, linear), dot(colorRedGreenRow2, linear));
}

vec3 colorSimulateBlueYellow(vec3 linear) {
    if (dot(colorTritanSplit, linear) >= 0.0) {
        return vec3(dot(colorBlueSideRow0, linear), dot(colorBlueSideRow1, linear), dot(colorBlueSideRow2, linear));
    }
    return vec3(dot(colorRedSideRow0, linear), dot(colorRedSideRow1, linear), dot(colorRedSideRow2, linear));
}

vec3 colorCollapseChroma(vec3 linear) {
    return mix(linear, vec3(dot(linear, COLOR_LUMA)), colorCombinedLoss);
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

vec3 colorSeen(vec3 linear, out vec2 lost) {
    vec3 redGreenSeen = colorSimulateRedGreen(linear);
    vec3 tritanSeen = colorSimulateBlueYellow(redGreenSeen);
    vec3 seen = colorCollapseChroma(tritanSeen);
    vec3 combinedError = tritanSeen - seen;
    lost = vec2(dot(linear - redGreenSeen + combinedError, colorRedGreenLost), dot(redGreenSeen - tritanSeen + combinedError, colorBlueYellowLost));
    return seen;
}

vec3 colorVisible(vec3 seen) {
    return vec3(dot(seen, colorRedGreenCarrier), dot(seen, colorBlueYellowCarrier), dot(seen, COLOR_LUMA));
}

// Lost signal times the visible channel it may be pushed along: red-green by its carrier and by lightness, blue-yellow likewise.
vec4 colorProducts(vec2 lost, vec3 seen) {
    vec3 visible = colorVisible(seen);
    return vec4(lost.x * visible.x, lost.x * visible.z, lost.y * visible.y, lost.y * visible.z);
}

// Flips a neighbourhood whose lost and visible differences run against each other, so the two add instead of cancelling.
// The sign comes from their covariance over the blur window, not from single pixels, so texture and noise do not scramble it.
vec4 colorVisibleSigns(vec2 meanLost, vec3 meanSeen, vec4 meanProducts) {
    vec4 covariance = meanProducts - colorProducts(meanLost, meanSeen);
    return mix(vec4(1.0), sign(covariance), smoothstep(vec4(0.0), vec4(COLOR_SIGN_RANGE), abs(covariance)));
}

vec3 colorCorrect(vec3 linear, vec2 localLost, vec4 signs) {
    vec3 corrected = linear + colorCarrierGains.x * localLost.x * signs.x * colorRedGreenCarrier + colorCarrierGains.y * localLost.y * signs.z * colorBlueYellowCarrier;
    float peak = max(linear.r, max(linear.g, linear.b));
    corrected *= exp((colorLightnessGains.x * localLost.x * signs.y + colorLightnessGains.y * localLost.y * signs.w) / (peak + COLOR_DARK_FLOOR));
    return colorFitDisplay(corrected, dot(max(corrected, vec3(0.0)), COLOR_LUMA));
}

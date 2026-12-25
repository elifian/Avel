const vec3 COLOR_LUMA = vec3(0.2126, 0.7152, 0.0722);
const float COLOR_DARK_FLOOR = 0.05;
const float COLOR_LIGHTEN_ONSET = 0.03;
const float COLOR_SHIFT_ONSET = 0.02;
const float COLOR_WHITE_ONSET = 0.05;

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
uniform vec3 colorRedGreenLightness;
uniform vec3 colorRedGreenShift;
uniform vec3 colorBlueYellowLost;
uniform vec3 colorBlueYellowCarrier;
uniform vec3 colorBlueYellowLightness;
uniform vec3 colorBlueYellowShift;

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

// Leaves zero with zero slope and runs parallel to x a few onsets later. Through the steep sRGB toe a straight start from zero shows as a stripe.
float colorEaseIn(float x, float onset) {
    return x - onset * tanh(x / onset);
}

// Lightening eases into the display top instead of being clipped there, and the luminance that does not fit turns into white, which eases in
// as well. A hard clip leaves a kink in smooth gradients, at the yellow end of a hue bar first; without the white a colour at the top, like
// the violet end of the bar, could not get lighter at all.
vec3 colorLighten(vec3 linear, float lighten) {
    if (lighten <= 0.0) {
        return linear * exp(lighten);
    }
    float peak = max(linear.r, max(linear.g, linear.b));
    float headroom = max(1.0 - peak, 1.0e-6);
    float lifted = peak + headroom * (1.0 - exp(-peak * (exp(lighten) - 1.0) / headroom));
    vec3 kneed = linear * (lifted / max(peak, 1.0e-6));
    float withheld = dot(linear, COLOR_LUMA) * exp(lighten) - dot(kneed, COLOR_LUMA);
    return mix(kneed, vec3(1.0), clamp(colorEaseIn(max(withheld, 0.0), COLOR_WHITE_ONSET), 0.0, 1.0));
}

// A channel the shift pushes down approaches zero instead of being clipped there: a clip draws a corner across smooth gradients, like the
// blue running out of orange on a hue bar.
vec3 colorAddShift(vec3 base, vec3 shift) {
    vec3 floored = max(base, vec3(1.0e-6));
    return mix(floored * exp(min(shift, 0.0) / floored), base + shift, step(0.0, shift));
}

// The shift can still pass the display top; scaling back keeps its hue.
vec3 colorFitDisplay(vec3 linear) {
    float peak = max(linear.r, max(linear.g, linear.b));
    return peak > 1.0 ? linear / peak : linear;
}

// Lightness in 0..1 (CIE L* / 100) centred on mid grey, the curve the correction strength was fitted against.
float colorLightness(vec3 linear) {
    float luma = dot(linear, COLOR_LUMA);
    return (luma > 0.008856 ? 1.16 * pow(luma, 1.0 / 3.0) - 0.16 : 9.033 * luma) - 0.5;
}

// The lost signal of each axis moves lightness and the hue the observer still sees along its carrier. How much and which way depends on the pixel's
// own lightness and seen carrier chroma, so a pair the observer already tells apart keeps its order: lightness alone, one sign everywhere, pulls the
// light green and the dark red of vanilla dyes together. Per pixel and absolute: a smooth ramp, like a colour picker, has no edges for a local
// correction to work on. Grey loses nothing and stays put.
vec3 colorCorrect(vec3 linear) {
    vec3 redGreenSeen = colorSimulateRedGreen(linear);
    vec3 tritanSeen = colorSimulateBlueYellow(redGreenSeen);
    vec3 seen = colorCollapseChroma(tritanSeen);
    vec3 combinedError = tritanSeen - seen;
    float scale = max(linear.r, max(linear.g, linear.b)) + COLOR_DARK_FLOOR;
    float redGreenLost = dot(linear - redGreenSeen + combinedError, colorRedGreenLost);
    float blueYellowLost = dot(redGreenSeen - tritanSeen + combinedError, colorBlueYellowLost);
    vec3 seenChroma = seen - dot(seen, COLOR_LUMA);
    float lightness = colorLightness(linear);
    vec3 redGreenTerms = vec3(1.0, lightness, dot(seenChroma, colorRedGreenCarrier) / scale);
    vec3 blueYellowTerms = vec3(1.0, lightness, dot(seenChroma, colorBlueYellowCarrier) / scale);
    // A colour at the display top can only get darker, so lightening and darkening meet at a corner there; easing both in rounds it.
    float lighten = colorEaseIn((redGreenLost * dot(colorRedGreenLightness, redGreenTerms) + blueYellowLost * dot(colorBlueYellowLightness, blueYellowTerms)) / scale, COLOR_LIGHTEN_ONSET);
    float redGreenShift = colorEaseIn(redGreenLost * dot(colorRedGreenShift, redGreenTerms), COLOR_SHIFT_ONSET);
    float blueYellowShift = colorEaseIn(blueYellowLost * dot(colorBlueYellowShift, blueYellowTerms), COLOR_SHIFT_ONSET);
    return colorFitDisplay(colorAddShift(colorLighten(linear, lighten), redGreenShift * colorRedGreenCarrier + blueYellowShift * colorBlueYellowCarrier));
}

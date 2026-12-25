#version 150

uniform sampler2D avel_color;
uniform sampler2D avel_motion;
uniform sampler2D avel_reactive;
uniform sampler2D avel_previousHistory;
uniform sampler2D avel_previousReactive;
uniform sampler2D avel_previousState;
uniform sampler2D avel_previousCycle;
uniform vec2 avel_jitter;
uniform vec2 avel_inputSize;
uniform vec2 avel_outputSize;
uniform float avel_hasHistory;
// A full jitter cycle; avel_maxAccumulation is shortened at low frame rates for moving pixels only, since a still pixel
// that forgets part of the cycle ripples.
uniform float avel_stillAccumulation;
uniform float avel_maxAccumulation;
uniform float avel_frameScale;
const int MAX_REJECT_ZONES = 16;
uniform vec4 avel_rejectZones[MAX_REJECT_ZONES];
uniform int avel_rejectZoneCount;
uniform float avel_projectionScale;
uniform float avel_relight;
uniform float avel_lockDecay;
uniform float avel_sharpness;
uniform int avel_frameIndex;

// Alpha: HISTORY_LOCKED while the colour is the mean of the last whole jitter cycle, HISTORY_MEASURED while it is not but
// the state holds the luma of that mean, 0 when there is none.
out vec4 avel_history;
// Accumulated count, lock, samples in the running cycle plus their largest luma deviation from the reference in its
// fraction, then the reference: the largest deviation of the last cycle from its mean while locked, the luma of that mean
// while measured, the first sample's luma in the first cycle.
out vec4 avel_state;
// Weighted sum of the samples since the cycle began and the sum of their weights.
out vec4 avel_cycle;
out vec4 avel_fragColor;

const float LANCZOS_RADIUS_SQUARED = 4.0;
const float MIN_WEIGHT = 0.05;
const float REACTIVE_ACCUMULATION = 2.0;
const float BOX_TENT_RADIUS = 1.5;
const float BOX_RANGE_SIGMA = 2.0;
const float BOX_MIN_EXTENT = 2.0 / 255.0;
const float MOTION_FULL_PIXELS = 1.0;
const float MOTION_WINDOW_PIXELS = 4.0;
const float MOTION_ACCUMULATION_SCALE = 0.4;
const float STILL_PIXELS = 0.25;
const float REACTIVE_START_SIGMA = 5.0;
const float REACTIVE_FULL_SIGMA = 15.0;
const float REACTIVE_MIN_SIGMA = 1.0 / 255.0;
const float ENTITY_REACTIVE = 0.55;
const float HAND_REACTIVE = 0.7;
const float ENTITY_BOX_SIGMA = 1.5;
const float ENTITY_ACCUMULATION = 2.0;
const float SKY_DISTANCE = 5.0e4;
const float SUBPIXEL_FULL_PIXELS = 1.0;
const float SUBPIXEL_START_PIXELS = 3.0;
const float SUBPIXEL_BOX_SIGMA = 2.0;
const float SUBPIXEL_ACCUMULATION_BOOST = 3.0;
const float SUBPIXEL_REJECT_START_SIGMA = 10.0;
const float SUBPIXEL_REJECT_FULL_SIGMA = 30.0;
const float RELIGHT_ACCUMULATION = 2.0;
const float LOCK_THRESHOLD = 1.0;
const float LOCK_MAX = 2.0;
const float MIN_NEW_LOCK = 0.01;
const float TRUSTED_COUNT = 3.0;
const float HISTORY_STEP = 1.0 / 1023.0;
const float SHARPEN_LOBE_LIMIT = 0.25 - 1.0 / 16.0;
const vec3 SHARPEN_LUMA = vec3(0.5, 1.0, 0.5);
// Deviations kept in the fraction of the sample count are rounded up to steps exact in half floats up to 32 samples.
const float DEVIATION_STEPS = 64.0;
const float MEAN_TOLERANCE = 1.0 / 1024.0;
const float STILL_TRAVEL_PIXELS = 0.01;
const float CHANGE_TOLERANCE = 2.0 / 255.0;
const float HISTORY_LOCKED = 1.0;
const float HISTORY_MEASURED = 1.0 / 3.0;

vec3 toYCoCg(vec3 rgb) {
    return vec3(dot(rgb, vec3(0.25, 0.5, 0.25)), dot(rgb, vec3(0.5, 0.0, -0.5)), dot(rgb, vec3(-0.25, 0.5, -0.25)));
}

vec3 toRgb(vec3 ycocg) {
    return vec3(ycocg.x + ycocg.y - ycocg.z, ycocg.x + ycocg.z, ycocg.x - ycocg.y - ycocg.z);
}

float lanczos2(float x) {
    float squared = min(x * x, LANCZOS_RADIUS_SQUARED);
    float a = 0.4 * squared - 1.0;
    float b = 0.25 * squared - 1.0;
    return (1.5625 * a * a - 0.5625) * b * b;
}

vec3 fetchColor(ivec2 texel) {
    return toYCoCg(texelFetch(avel_color, clamp(texel, ivec2(0), ivec2(avel_inputSize) - 1), 0).rgb);
}

vec4 historyCatmullRom(vec2 uv) {
    vec2 position = uv * avel_outputSize;
    vec2 center = floor(position - 0.5) + 0.5;
    vec2 f = position - center;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2;
    vec2 texel = 1.0 / avel_outputSize;
    vec2 p0 = (center - 1.0) * texel;
    vec2 p3 = (center + 2.0) * texel;
    vec2 p12 = (center + w2 / w12) * texel;
    vec4 sum = texture(avel_previousHistory, vec2(p12.x, p0.y)) * w12.x * w0.y
            + texture(avel_previousHistory, vec2(p0.x, p12.y)) * w0.x * w12.y
            + texture(avel_previousHistory, p12) * w12.x * w12.y
            + texture(avel_previousHistory, vec2(p3.x, p12.y)) * w3.x * w12.y
            + texture(avel_previousHistory, vec2(p12.x, p3.y)) * w12.x * w3.y;
    float weight = w12.x * w0.y + w0.x * w12.y + w12.x * w12.y + w3.x * w12.y + w12.x * w3.y;
    return max(sum / weight, vec4(0.0));
}

vec3 clipTowardsCentre(vec3 color, vec3 centre, vec3 extents) {
    vec3 offset = color - centre;
    vec3 units = abs(offset / (extents + 1.0e-5));
    float farthest = max(units.x, max(units.y, units.z));
    return farthest > 1.0 ? centre + offset / farthest : color;
}

bool isInsideScreen(vec2 uv) {
    return all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)));
}

// Noise one quantization step wide, different per pixel and frame, so that rounding to the 10 bit history keeps the
// accumulated value on average instead of sticking a step away from it. Uniform rather than triangular: the
// sharpening amplifies the noise, and uniform noise has half the power.
float ditherNoise(ivec2 texel) {
    vec2 pixel = vec2(texel) + vec2(5.588238, 7.0) * float(avel_frameIndex & 63);
    return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715)))) - 0.5;
}

// RCAS over the previous history around the previous position, returned as the change it makes to the centre. Adding
// it to the resolve sharpens the converged history instead of amplifying the jitter of the current samples.
vec3 sharpening(vec3 e, vec2 previousUv) {
    vec2 step = 1.0 / avel_outputSize;
    vec3 b = texture(avel_previousHistory, previousUv - vec2(0.0, step.y)).rgb;
    vec3 d = texture(avel_previousHistory, previousUv - vec2(step.x, 0.0)).rgb;
    vec3 f = texture(avel_previousHistory, previousUv + vec2(step.x, 0.0)).rgb;
    vec3 h = texture(avel_previousHistory, previousUv + vec2(0.0, step.y)).rgb;
    vec3 minRing = min(min(b, d), min(f, h));
    vec3 maxRing = max(max(b, d), max(f, h));
    vec3 hitMin = min(minRing, e) / (4.0 * maxRing + 1.0e-5);
    vec3 hitMax = (1.0 - max(maxRing, e)) / (4.0 * minRing - 4.0 - 1.0e-5);
    vec3 lobes = max(-hitMin, hitMax);
    float lobe = max(-SHARPEN_LOBE_LIMIT, min(max(lobes.r, max(lobes.g, lobes.b)), 0.0)) * avel_sharpness;
    vec4 ringLuma = vec4(dot(b, SHARPEN_LUMA), dot(d, SHARPEN_LUMA), dot(f, SHARPEN_LUMA), dot(h, SHARPEN_LUMA));
    float lumaE = dot(e, SHARPEN_LUMA);
    float lumaMin = min(lumaE, min(min(ringLuma.x, ringLuma.y), min(ringLuma.z, ringLuma.w)));
    float lumaMax = max(lumaE, max(max(ringLuma.x, ringLuma.y), max(ringLuma.z, ringLuma.w)));
    float noise = abs(dot(ringLuma, vec4(0.25)) - lumaE) / max(lumaMax - lumaMin, 1.0e-5);
    lobe *= 1.0 - 0.5 * clamp(noise, 0.0, 1.0);
    return (lobe * (b + d + f + h) + e) / (4.0 * lobe + 1.0) - e;
}

bool isRejected(ivec2 texel) {
    vec2 pixel = vec2(texel) + 0.5;
    for (int index = 0; index < avel_rejectZoneCount; index++) {
        vec4 zone = avel_rejectZones[index];
        if (all(greaterThanEqual(pixel, zone.xy)) && all(lessThan(pixel, zone.zw))) return true;
    }
    return false;
}

bool hasEntityAround(sampler2D mask, ivec2 center) {
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            if (texelFetch(mask, clamp(center + ivec2(x, y), ivec2(0), maxTexel), 0).r >= ENTITY_REACTIVE) return true;
        }
    }
    return false;
}

// A still pixel of an unchanged scene sees the same samples every jitter cycle, so it shows their exact mean once a cycle
// repeats the last one, or right after the first, and holds it until a sample leaves the deviation that cycle had.
// Exponential blending of the same samples keeps stepping on thin lines hit in a few phases.
void resolveStill(ivec2 texel, vec3 currentRgb, float weight, inout vec3 rgb, inout vec4 historyOut, out vec2 cycleState, out vec4 cycle) {
    vec4 previousHistory = texelFetch(avel_previousHistory, texel, 0);
    vec4 previousState = texelFetch(avel_previousState, texel, 0);
    vec4 previousCycle = texelFetch(avel_previousCycle, texel, 0);
    float rawLuma = toYCoCg(previousHistory.rgb).x;
    float currentLuma = toYCoCg(currentRgb).x;
    bool isLocked = previousHistory.a > 0.5 * (HISTORY_LOCKED + HISTORY_MEASURED);
    bool isMeasured = previousHistory.a > 0.5 * HISTORY_MEASURED;
    float measure = previousState.a;
    if (isLocked && abs(currentLuma - rawLuma) > measure + CHANGE_TOLERANCE) {
        isLocked = false;
        measure = rawLuma;
    }
    float samples = floor(previousState.b);
    if (samples == 0.0 && !isMeasured) measure = currentLuma;
    // Deviations are taken against a luma fixed through the cycle, so their bound against the mean is exact.
    float reference = isLocked ? rawLuma : measure;
    float deviation = abs(currentLuma - reference);
    float spread = samples > 0.0 ? max(previousState.b - samples, deviation) : deviation;
    cycle = samples > 0.0 ? previousCycle + vec4(currentRgb * weight, weight) : vec4(currentRgb * weight, weight);
    samples += 1.0;
    if (samples >= avel_stillAccumulation) {
        vec3 cycleMean = clamp(cycle.rgb / cycle.a, 0.0, 1.0);
        float cycleLuma = toYCoCg(cycleMean).x;
        bool isRepeated = abs(cycleLuma - reference) <= (isLocked ? 1.5 * HISTORY_STEP : MEAN_TOLERANCE);
        if (!isMeasured || isRepeated) {
            rgb = cycleMean;
            historyOut = vec4(cycleMean, HISTORY_LOCKED);
            cycleState = vec2(0.0, spread + abs(cycleLuma - reference) + 1.0 / DEVIATION_STEPS + HISTORY_STEP);
        } else {
            historyOut.a = HISTORY_MEASURED;
            cycleState = vec2(0.0, cycleLuma);
        }
        cycle = vec4(0.0);
        return;
    }
    cycleState = vec2(samples + min(ceil(spread * DEVIATION_STEPS), DEVIATION_STEPS - 1.0) / DEVIATION_STEPS, measure);
    if (isLocked) {
        rgb = previousHistory.rgb;
        historyOut = previousHistory;
    } else {
        historyOut.a = isMeasured ? HISTORY_MEASURED : 0.0;
    }
}

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    vec2 uv = (vec2(texel) + 0.5) / avel_outputSize;
    vec2 position = uv * avel_inputSize + avel_jitter;
    ivec2 nearest = clamp(ivec2(floor(position)), ivec2(0), ivec2(avel_inputSize) - 1);

    vec3 upsampled = vec3(0.0);
    float kernelSum = 0.0;
    vec3 moment1 = vec3(0.0);
    vec3 moment2 = vec3(0.0);
    float boxWeight = 0.0;
    vec3 neighbourMin = vec3(1.0e4);
    vec3 neighbourMax = vec3(-1.0e4);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 texel = nearest + ivec2(x, y);
            vec3 color = fetchColor(texel);
            vec2 offset = vec2(texel) + 0.5 - position;
            float weight = lanczos2(offset.x) * lanczos2(offset.y);
            upsampled += color * weight;
            kernelSum += weight;
            vec2 tent = max(1.0 - abs(offset) / BOX_TENT_RADIUS, vec2(0.0));
            float tentWeight = tent.x * tent.y;
            moment1 += color * tentWeight;
            moment2 += color * color * tentWeight;
            boxWeight += tentWeight;
            neighbourMin = min(neighbourMin, color);
            neighbourMax = max(neighbourMax, color);
        }
    }
    vec3 current = clamp(upsampled / max(kernelSum, MIN_WEIGHT), neighbourMin, neighbourMax);
    vec3 centre = moment1 / max(boxWeight, 1.0e-5);
    vec3 deviation = sqrt(max(moment2 / max(boxWeight, 1.0e-5) - centre * centre, vec3(0.0)));

    vec2 nearestOffset = vec2(nearest) + 0.5 - position;
    float currentWeight = max(lanczos2(nearestOffset.x) * lanczos2(nearestOffset.y), MIN_WEIGHT);

    vec4 motion = texelFetch(avel_motion, nearest, 0);
    vec4 reactiveMasks = texelFetch(avel_reactive, nearest, 0);
    float reactive = reactiveMasks.r;
    vec2 previousUv = uv + motion.xy;
    bool hasHistory = avel_hasHistory > 0.5 && isInsideScreen(previousUv) && !isRejected(texel);
    bool isEntity = reactive >= ENTITY_REACTIVE;

    float disocclusion = hasHistory ? reactiveMasks.a : 0.0;
    // A hand drawn without a known pose moves on screen with zero motion, and a lock inside it holds the texture it slid
    // away from as long as the new texels keep near its luma; wherever such a hand is or was, zero motion is not still.
    bool isHand = reactive >= HAND_REACTIVE;
    if (hasHistory) {
        ivec2 previousTexel = clamp(ivec2(previousUv * avel_inputSize), ivec2(0), ivec2(avel_inputSize) - 1);
        float previousReactive = texelFetch(avel_previousReactive, previousTexel, 0).r;
        bool wasEntity = previousReactive >= ENTITY_REACTIVE;
        bool isCovered = isEntity && !hasEntityAround(avel_previousReactive, previousTexel);
        bool isUncovered = wasEntity && !hasEntityAround(avel_reactive, nearest);
        if (isCovered || isUncovered) disocclusion = 1.0;
        isEntity = isEntity || wasEntity;
        isHand = isHand || previousReactive >= HAND_REACTIVE;
    }

    float travelPixels = length(motion.xy * avel_outputSize);
    float motionRamp = max(smoothstep(0.0, MOTION_FULL_PIXELS, travelPixels / avel_frameScale),
            smoothstep(0.0, MOTION_WINDOW_PIXELS, travelPixels * avel_maxAccumulation));

    vec2 previousState = hasHistory ? texture(avel_previousState, previousUv).rg : vec2(0.0);
    float lock = previousState.g;
    float lockDecrease = max(max(reactive, disocclusion), avel_relight);
    lock = max(lock - lockDecrease * LOCK_MAX, 0.0);
    float lockContribution = clamp(lock - LOCK_THRESHOLD, 0.0, 1.0);
    ivec2 lockTexel = ivec2(floor((vec2(nearest) + 0.5 - avel_jitter) / avel_inputSize * avel_outputSize));
    float newLock = all(equal(lockTexel, texel)) ? reactiveMasks.b : 0.0;
    lock = min(lock + (newLock > MIN_NEW_LOCK ? newLock : 0.0), LOCK_MAX);
    lock = max(lock - avel_lockDecay * (1.0 - lockDecrease), 0.0);
    lock = isInsideScreen(uv - motion.xy) ? lock : 0.0;

    float previousCount = previousState.r;
    float trust = isEntity ? 0.0 : max(reactiveMasks.g, lockContribution) * (1.0 - disocclusion) * clamp(previousCount / TRUSTED_COUNT, 0.0, 1.0);

    float historyCount = 0.0;
    vec3 history = current;
    vec3 raw = current;
    float maxAccumulation = mix(avel_stillAccumulation, avel_maxAccumulation, smoothstep(0.0, STILL_PIXELS, travelPixels));
    if (hasHistory) {
        raw = toYCoCg(historyCatmullRom(previousUv).rgb);
        float blockPixels = motion.z < SKY_DISTANCE
                ? 0.5 * avel_projectionScale * avel_inputSize.y / max(motion.z, 1.0e-3) : SUBPIXEL_START_PIXELS;
        float subpixel = 1.0 - smoothstep(SUBPIXEL_FULL_PIXELS, SUBPIXEL_START_PIXELS, blockPixels);
        float boxSigma = isEntity ? ENTITY_BOX_SIGMA : BOX_RANGE_SIGMA + subpixel * SUBPIXEL_BOX_SIGMA;
        vec3 extents = max(deviation * boxSigma, vec3(BOX_MIN_EXTENT));
        vec3 clipped = clipTowardsCentre(raw, centre, extents);
        vec3 sigmas = abs(raw - centre) / max(deviation, vec3(REACTIVE_MIN_SIGMA));
        float rejected = smoothstep(mix(REACTIVE_START_SIGMA, SUBPIXEL_REJECT_START_SIGMA, subpixel),
                mix(REACTIVE_FULL_SIGMA, SUBPIXEL_REJECT_FULL_SIGMA, subpixel), max(sigmas.x, max(sigmas.y, sigmas.z))) * (1.0 - trust);
        reactive = max(reactive, rejected);
        float staticSubpixel = isEntity ? 0.0 : subpixel * (1.0 - motionRamp) * (1.0 - reactive);
        float clampStrength = (1.0 - staticSubpixel * (1.0 - disocclusion)) * (1.0 - trust);
        history = mix(raw, clipped, clampStrength);
        maxAccumulation = mix(maxAccumulation, max(maxAccumulation * MOTION_ACCUMULATION_SCALE, REACTIVE_ACCUMULATION),
                motionRamp);
        maxAccumulation *= 1.0 + SUBPIXEL_ACCUMULATION_BOOST * staticSubpixel;
        maxAccumulation = isEntity ? ENTITY_ACCUMULATION : mix(maxAccumulation, REACTIVE_ACCUMULATION, reactive);
        maxAccumulation = min(maxAccumulation, mix(maxAccumulation, RELIGHT_ACCUMULATION, avel_relight));
        historyCount = min(previousCount, maxAccumulation) * (1.0 - disocclusion);
    }
    float count = min(historyCount + currentWeight, maxAccumulation);
    vec3 resolved = mix(history, current, currentWeight / max(count, currentWeight));
    vec3 rgb = clamp(toRgb(resolved), 0.0, 1.0);
    float noise = ditherNoise(texel);
    vec4 historyOut = vec4(rgb + noise * HISTORY_STEP, 0.0);
    vec2 cycleState = vec2(0.0);
    vec4 cycle = vec4(0.0);
    if (hasHistory && travelPixels < STILL_TRAVEL_PIXELS && disocclusion == 0.0 && !isHand) {
        resolveStill(texel, toRgb(current), currentWeight * currentWeight * currentWeight, rgb, historyOut, cycleState, cycle);
    }
    avel_history = historyOut;
    avel_state = vec4(count, lock, cycleState);
    avel_cycle = cycle;
    vec3 shown = rgb;
    if (hasHistory && avel_sharpness > 0.0) {
        vec3 rawRgb = clamp(toRgb(raw), 0.0, 1.0);
        shown = clamp(rgb + sharpening(rawRgb, previousUv) * (1.0 - disocclusion), 0.0, 1.0);
    }
    avel_fragColor = vec4(shown, 1.0);
}

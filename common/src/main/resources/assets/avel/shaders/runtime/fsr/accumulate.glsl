#version 150

uniform sampler2D avel_color;
uniform sampler2D avel_motion;
uniform sampler2D avel_reactive;
uniform sampler2D avel_history;
uniform sampler2D avel_previousReactive;
uniform sampler2D avel_previousLock;
#ifdef AVEL_SCATTERED_DEPTH
uniform usampler2D avel_previousDepth;
#else
uniform sampler2D avel_previousDepth;
#endif
uniform vec2 avel_jitter;
uniform vec2 avel_inputSize;
uniform vec2 avel_outputSize;
uniform float avel_hasHistory;
uniform float avel_maxAccumulation;
uniform float avel_frameScale;
const int MAX_REJECT_ZONES = 16;
uniform vec4 avel_rejectZones[MAX_REJECT_ZONES];
uniform int avel_rejectZoneCount;
uniform float avel_projectionScale;
uniform float avel_relight;
uniform float avel_lockDecay;

#ifdef AVEL_COMPUTE
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) writeonly uniform image2D avel_output;
layout(r16f, binding = 1) writeonly uniform image2D avel_lockImage;
#else
out vec4 avel_fragColor;
out vec4 avel_lock;
#endif

const float LANCZOS_RADIUS_SQUARED = 4.0;
const float MIN_WEIGHT = 0.05;
const float REACTIVE_ACCUMULATION = 2.0;
const float DEPTH_CLIP_START = 0.02;
const float DEPTH_CLIP_END = 0.06;
const float BOX_TENT_RADIUS = 1.5;
const float BOX_RANGE_SIGMA = 2.0;
const float BOX_MIN_EXTENT = 2.0 / 255.0;
const float MOTION_FULL_PIXELS = 1.0;
const float MOTION_WINDOW_PIXELS = 4.0;
const float MOTION_ACCUMULATION_SCALE = 0.4;
const float REACTIVE_START_SIGMA = 5.0;
const float REACTIVE_FULL_SIGMA = 15.0;
const float REACTIVE_MIN_SIGMA = 1.0 / 255.0;
const float ENTITY_REACTIVE = 0.55;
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
    vec4 sum = texture(avel_history, vec2(p12.x, p0.y)) * w12.x * w0.y
            + texture(avel_history, vec2(p0.x, p12.y)) * w0.x * w12.y
            + texture(avel_history, p12) * w12.x * w12.y
            + texture(avel_history, vec2(p3.x, p12.y)) * w3.x * w12.y
            + texture(avel_history, vec2(p12.x, p3.y)) * w12.x * w3.y;
    float weight = w12.x * w0.y + w0.x * w12.y + w12.x * w12.y + w3.x * w12.y + w12.x * w3.y;
    return max(sum / weight, vec4(0.0));
}

#ifdef AVEL_SCATTERED_DEPTH
uint storedBits(ivec2 texel) {
    return texelFetch(avel_previousDepth, clamp(texel, ivec2(0), ivec2(avel_inputSize) - 1), 0).r;
}

float previousDistance(vec2 previousUv) {
    ivec2 center = ivec2(previousUv * avel_inputSize);
    uvec4 upperLeft = textureGather(avel_previousDepth, vec2(center) / avel_inputSize);
    uvec4 lowerRight = textureGather(avel_previousDepth, vec2(center + 1) / avel_inputSize);
    uvec4 quads = max(upperLeft, lowerRight);
    uint corners = max(storedBits(center + ivec2(1, -1)), storedBits(center + ivec2(-1, 1)));
    return uintBitsToFloat(max(max(max(quads.x, quads.y), max(quads.z, quads.w)), corners));
}
#else
float previousDistance(vec2 previousUv) {
    ivec2 center = ivec2(previousUv * avel_inputSize);
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    float farthest = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            farthest = max(farthest, texelFetch(avel_previousDepth, clamp(center + ivec2(x, y), ivec2(0), maxTexel), 0).z);
        }
    }
    return farthest;
}
#endif

vec3 clipTowardsCentre(vec3 color, vec3 centre, vec3 extents) {
    vec3 offset = color - centre;
    vec3 units = abs(offset / (extents + 1.0e-5));
    float farthest = max(units.x, max(units.y, units.z));
    return farthest > 1.0 ? centre + offset / farthest : color;
}

bool isInsideScreen(vec2 uv) {
    return all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)));
}

void store(ivec2 texel, vec4 color, float lock) {
#ifdef AVEL_COMPUTE
    imageStore(avel_output, texel, color);
    imageStore(avel_lockImage, texel, vec4(lock));
#else
    avel_fragColor = color;
    avel_lock = vec4(lock);
#endif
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

void main() {
#ifdef AVEL_COMPUTE
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(texel, ivec2(avel_outputSize)))) {
        return;
    }
#else
    ivec2 texel = ivec2(gl_FragCoord.xy);
#endif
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
    vec3 reactiveMasks = texelFetch(avel_reactive, nearest, 0).rgb;
    float reactive = reactiveMasks.r;
    vec2 previousUv = uv + motion.xy;
    bool hasHistory = avel_hasHistory > 0.5 && isInsideScreen(previousUv) && !isRejected(texel);
    bool isEntity = reactive >= ENTITY_REACTIVE;

    float disocclusion = 0.0;
    if (hasHistory && motion.w > 0.0) {
        float stored = previousDistance(previousUv);
        disocclusion = smoothstep(DEPTH_CLIP_START, DEPTH_CLIP_END, (motion.w - stored) / motion.w);
    }
    if (hasHistory) {
        ivec2 previousTexel = clamp(ivec2(previousUv * avel_inputSize), ivec2(0), ivec2(avel_inputSize) - 1);
        bool wasEntity = texelFetch(avel_previousReactive, previousTexel, 0).r >= ENTITY_REACTIVE;
        bool isCovered = isEntity && !hasEntityAround(avel_previousReactive, previousTexel);
        bool isUncovered = wasEntity && !hasEntityAround(avel_reactive, nearest);
        if (isCovered || isUncovered) disocclusion = 1.0;
        isEntity = isEntity || wasEntity;
    }

    float travelPixels = length(motion.xy * avel_outputSize);
    float motionRamp = max(smoothstep(0.0, MOTION_FULL_PIXELS, travelPixels / avel_frameScale),
            smoothstep(0.0, MOTION_WINDOW_PIXELS, travelPixels * avel_maxAccumulation));

    float lock = hasHistory ? texture(avel_previousLock, previousUv).r : 0.0;
    float lockDecrease = max(max(reactive, disocclusion), avel_relight);
    lock = max(lock - lockDecrease * LOCK_MAX, 0.0);
    float lockContribution = clamp(lock - LOCK_THRESHOLD, 0.0, 1.0);
    ivec2 lockTexel = ivec2(floor((vec2(nearest) + 0.5 - avel_jitter) / avel_inputSize * avel_outputSize));
    float newLock = all(equal(lockTexel, texel)) ? reactiveMasks.b : 0.0;
    lock = min(lock + (newLock > MIN_NEW_LOCK ? newLock : 0.0), LOCK_MAX);
    lock = max(lock - avel_lockDecay * (1.0 - lockDecrease), 0.0);
    lock = isInsideScreen(uv - motion.xy) ? lock : 0.0;

    float previousCount = hasHistory ? texture(avel_history, previousUv).a : 0.0;
    float trust = isEntity ? 0.0 : max(reactiveMasks.g, lockContribution) * (1.0 - disocclusion) * clamp(previousCount / TRUSTED_COUNT, 0.0, 1.0);

    float historyCount = 0.0;
    vec3 history = current;
    float maxAccumulation = avel_maxAccumulation;
    if (hasHistory) {
        vec3 raw = toYCoCg(historyCatmullRom(previousUv).rgb);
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
    store(texel, vec4(clamp(toRgb(resolved), 0.0, 1.0), count), lock);
}

#version 150

uniform sampler2D lumen_color;
uniform sampler2D lumen_motion;
uniform sampler2D lumen_reactive;
uniform sampler2D lumen_history;
#ifdef LUMEN_SCATTERED_DEPTH
uniform usampler2D lumen_previousDepth;
#else
uniform sampler2D lumen_previousDepth;
#endif
uniform vec2 lumen_jitter;
uniform vec2 lumen_inputSize;
uniform vec2 lumen_outputSize;
uniform float lumen_hasHistory;
uniform float lumen_maxAccumulation;

out vec4 lumen_fragColor;

const float PI = 3.14159265;
const float CLIP_SPREAD = 2.0;
const float MIN_WEIGHT = 0.05;
const float MIN_HISTORY_KEEP = 0.5;
const float REACTIVE_ACCUMULATION = 2.0;
const float DEPTH_CLIP_START = 0.02;
const float DEPTH_CLIP_END = 0.06;

vec3 toYCoCg(vec3 rgb) {
    return vec3(dot(rgb, vec3(0.25, 0.5, 0.25)), dot(rgb, vec3(0.5, 0.0, -0.5)), dot(rgb, vec3(-0.25, 0.5, -0.25)));
}

vec3 toRgb(vec3 ycocg) {
    return vec3(ycocg.x + ycocg.y - ycocg.z, ycocg.x + ycocg.z, ycocg.x - ycocg.y - ycocg.z);
}

float lanczos2(float x) {
    x = abs(x);
    if (x >= 2.0) {
        return 0.0;
    }
    if (x < 1.0e-4) {
        return 1.0;
    }
    float px = PI * x;
    return 2.0 * sin(px) * sin(px * 0.5) / (px * px);
}

vec3 fetchColor(ivec2 texel) {
    return toYCoCg(texelFetch(lumen_color, clamp(texel, ivec2(0), ivec2(lumen_inputSize) - 1), 0).rgb);
}

vec4 historyCatmullRom(vec2 uv) {
    vec2 position = uv * lumen_outputSize;
    vec2 center = floor(position - 0.5) + 0.5;
    vec2 f = position - center;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2;
    vec2 texel = 1.0 / lumen_outputSize;
    vec2 p0 = (center - 1.0) * texel;
    vec2 p3 = (center + 2.0) * texel;
    vec2 p12 = (center + w2 / w12) * texel;
    vec4 sum = texture(lumen_history, vec2(p12.x, p0.y)) * w12.x * w0.y
            + texture(lumen_history, vec2(p0.x, p12.y)) * w0.x * w12.y
            + texture(lumen_history, p12) * w12.x * w12.y
            + texture(lumen_history, vec2(p3.x, p12.y)) * w3.x * w12.y
            + texture(lumen_history, vec2(p12.x, p3.y)) * w12.x * w3.y;
    float weight = w12.x * w0.y + w0.x * w12.y + w12.x * w12.y + w3.x * w12.y + w12.x * w3.y;
    return max(sum / weight, vec4(0.0));
}

float storedDistance(ivec2 texel) {
    texel = clamp(texel, ivec2(0), ivec2(lumen_inputSize) - 1);
#ifdef LUMEN_SCATTERED_DEPTH
    return uintBitsToFloat(texelFetch(lumen_previousDepth, texel, 0).r);
#else
    return texelFetch(lumen_previousDepth, texel, 0).z;
#endif
}

float previousDistance(vec2 previousUv) {
    ivec2 center = ivec2(previousUv * lumen_inputSize);
    float farthest = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            farthest = max(farthest, storedDistance(center + ivec2(x, y)));
        }
    }
    return farthest;
}

void main() {
    vec2 uv = gl_FragCoord.xy / lumen_outputSize;
    vec2 position = uv * lumen_inputSize + lumen_jitter;
    ivec2 nearest = clamp(ivec2(floor(position)), ivec2(0), ivec2(lumen_inputSize) - 1);

    vec3 upsampled = vec3(0.0);
    float kernelSum = 0.0;
    vec3 moment1 = vec3(0.0);
    vec3 moment2 = vec3(0.0);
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
            moment1 += color;
            moment2 += color * color;
            neighbourMin = min(neighbourMin, color);
            neighbourMax = max(neighbourMax, color);
        }
    }
    vec3 current = clamp(upsampled / max(kernelSum, MIN_WEIGHT), neighbourMin, neighbourMax);
    vec3 mean = moment1 / 9.0;
    vec3 deviation = sqrt(max(moment2 / 9.0 - mean * mean, vec3(0.0)));

    vec2 nearestOffset = vec2(nearest) + 0.5 - position;
    float currentWeight = max(lanczos2(nearestOffset.x) * lanczos2(nearestOffset.y), MIN_WEIGHT);

    vec4 motion = texelFetch(lumen_motion, nearest, 0);
    float reactive = texelFetch(lumen_reactive, nearest, 0).r;
    vec2 previousUv = uv + motion.xy;
    vec3 boxMin = max(min(mean - CLIP_SPREAD * deviation, current), neighbourMin);
    vec3 boxMax = min(max(mean + CLIP_SPREAD * deviation, current), neighbourMax);
    bool isInside = all(greaterThanEqual(previousUv, vec2(0.0))) && all(lessThanEqual(previousUv, vec2(1.0)));
    bool hasHistory = lumen_hasHistory > 0.5 && isInside;

    float disocclusion = 0.0;
    if (hasHistory && motion.w > 0.0) {
        float stored = previousDistance(previousUv);
        disocclusion = smoothstep(DEPTH_CLIP_START, DEPTH_CLIP_END, (motion.w - stored) / motion.w);
    }


    float maxAccumulation = mix(lumen_maxAccumulation, REACTIVE_ACCUMULATION, reactive);
    float historyCount = 0.0;
    vec3 history = current;
    if (hasHistory) {
        vec4 stored = historyCatmullRom(previousUv);
        vec3 raw = toYCoCg(stored.rgb);
        vec3 clipped = clamp(raw, boxMin, boxMax);
        history = clipped;
        float rejection = length(raw - clipped) / max(mean.x, MIN_WEIGHT);
        historyCount = min(texture(lumen_history, previousUv).a * lumen_maxAccumulation, maxAccumulation)
                * clamp(1.0 - rejection * 0.5, MIN_HISTORY_KEEP, 1.0) * (1.0 - disocclusion);
    }
    float count = min(historyCount + currentWeight, maxAccumulation);
    vec3 resolved = mix(history, current, currentWeight / max(count, currentWeight));
    lumen_fragColor = vec4(clamp(toRgb(resolved), 0.0, 1.0), count / lumen_maxAccumulation);
}

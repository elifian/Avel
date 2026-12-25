#version 150

uniform sampler2D avel_color;
uniform sampler2D avel_depth;
uniform sampler2D avel_depthTerrain;
uniform sampler2D avel_sway;
uniform sampler2D avel_distantDepth;
uniform sampler2D avel_previousHistory;
uniform bool avel_hasDistantDepth;
uniform float avel_hasHistory;
uniform mat4 avel_viewReprojection;
uniform mat4 avel_inverseProjection;
uniform mat4 avel_distantInverseProjection;
uniform vec2 avel_inputSize;
uniform vec2 avel_jitter;
const int MAX_REJECT_ZONES = 16;
uniform vec4 avel_rejectZones[MAX_REJECT_ZONES];
uniform int avel_rejectZoneCount;
uniform float avel_sharpness;
uniform sampler2D avel_previousCycle;
uniform float avel_stillAccumulation;

// Alpha: 1 + the largest deviation of the last jitter cycle from its mean while locked to that mean, -(1 + the luma of
// that mean) while measured, sign * (MOVING_STATE + alternation confidence) while moving, 0 for none.
out vec4 avel_history;
// Sum of a still pixel's samples since its cycle began, then their count plus their largest deviation in the fraction.
out vec4 avel_cycle;
out vec4 avel_fragColor;

const float HAND_DEPTH = 0.56;
const float SKY_DEPTH = 1.0;
const float DEPTH_EPSILON = 1.0e-5;
const float SWAY_DISTANCE_TOLERANCE = 0.01;
const float CLIP_GAMMA = 1.25;
const float BLEND_STILL = 0.1;
const float BLEND_MOVING = 0.3;
const float MOVING_PIXELS = 4.0;
const float STILL_PIXELS = 0.01;
const float CHANGE_TOLERANCE = 2.0 / 255.0;
const float MEAN_TOLERANCE = 1.0 / 1024.0;
const float MAX_SPREAD = 0.99;
const float MOVING_STATE = 3.0;
const float SLOW_PIXELS = 0.35;
const float SLOW_BLEND = 1.0 / 64.0;
const float LUMA_DEADZONE = 1.0 / 255.0;
const float SHARPEN_LOBE_LIMIT = 0.25 - 1.0 / 16.0;
const vec3 SHARPEN_LUMA = vec3(0.5, 1.0, 0.5);

vec3 toYCoCg(vec3 color) {
    return vec3(dot(color, vec3(0.25, 0.5, 0.25)), dot(color, vec3(0.5, 0.0, -0.5)),
            dot(color, vec3(-0.25, 0.5, -0.25)));
}

vec3 fromYCoCg(vec3 color) {
    return vec3(color.x + color.y - color.z, color.x + color.z, color.x - color.y - color.z);
}

// Terrain depth is copied before entities, Flywheel and mod geometry draw; their sway proves it belongs to the visible
// surface by its distance tag (fragment_main_sway_motion.glsl).
bool ownsSway(vec4 sway, float distance) {
    return sway.z > 0.0 && abs(sway.z - distance) <= distance * SWAY_DISTANCE_TOLERANCE;
}

vec3 clipToBox(vec3 history, vec3 center, vec3 extent) {
    vec3 offset = history - center;
    vec3 scaled = abs(offset / max(extent, vec3(1.0e-4)));
    float largest = max(scaled.x, max(scaled.y, scaled.z));
    return largest > 1.0 ? center + offset / largest : history;
}

vec3 clipHistory(vec3 history, vec3 mean, vec3 extent) {
    return fromYCoCg(clipToBox(toYCoCg(history), mean, extent));
}

float maxComponent(vec3 value) {
    return max(value.r, max(value.g, value.b));
}

float luma(vec3 color) {
    return dot(color, vec3(0.25, 0.5, 0.25));
}

bool isRejected(ivec2 texel) {
    vec2 pixel = vec2(texel) + 0.5;
    for (int index = 0; index < avel_rejectZoneCount; index++) {
        vec4 zone = avel_rejectZones[index];
        if (all(greaterThanEqual(pixel, zone.xy)) && all(lessThan(pixel, zone.zw))) return true;
    }
    return false;
}

// RCAS over the history around the previous position. Its result minus the centre is added to the resolved colour, so
// the boost comes from the converged history and does not amplify the jitter of the current frame.
vec3 sharpening(vec3 e, vec2 historyUv) {
    vec2 step = 1.0 / avel_inputSize;
    vec3 b = texture(avel_previousHistory, historyUv - vec2(0.0, step.y)).rgb;
    vec3 d = texture(avel_previousHistory, historyUv - vec2(step.x, 0.0)).rgb;
    vec3 f = texture(avel_previousHistory, historyUv + vec2(step.x, 0.0)).rgb;
    vec3 h = texture(avel_previousHistory, historyUv + vec2(0.0, step.y)).rgb;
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

void store(ivec2 texel, vec3 color) {
    avel_history = vec4(color, 0.0);
    avel_cycle = vec4(0.0);
    avel_fragColor = vec4(color, 1.0);
}

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    vec3 current = texelFetch(avel_color, texel, 0).rgb;
    vec3 sum = vec3(0.0);
    vec3 squares = vec3(0.0);
    float nearestDepth = SKY_DEPTH;
    ivec2 nearest = texel;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
            vec3 neighbor = toYCoCg(texelFetch(avel_color, sampleTexel, 0).rgb);
            sum += neighbor;
            squares += neighbor * neighbor;
            float depth = texelFetch(avel_depth, sampleTexel, 0).r;
            if (depth < nearestDepth) {
                nearestDepth = depth;
                nearest = sampleTexel;
            }
        }
    }
    // A hand texel moves only by the hand's own pose motion, known when its sway carries a positive distance
    // (vertex_main_sway_entity_motion.glsl); the world texels around the hand keep no history, as the hand's motion is
    // not theirs and its edge would still them over a changing world.
    bool isHand = texelFetch(avel_depth, texel, 0).r < HAND_DEPTH;
    vec4 handSway = isHand ? texelFetch(avel_sway, texel, 0) : vec4(0.0);
    bool hasHandMotion = handSway.z > 0.0;
    if (avel_hasHistory < 0.5 || nearestDepth < HAND_DEPTH && !hasHandMotion || isRejected(texel)) {
        store(texel, current);
        return;
    }
    vec2 motion = -handSway.xy;
    if (!isHand) {
        bool isDistant = false;
        if (nearestDepth >= SKY_DEPTH && avel_hasDistantDepth) {
            float distantDepth = texelFetch(avel_distantDepth, texel, 0).r;
            if (distantDepth < SKY_DEPTH) {
                nearestDepth = distantDepth;
                nearest = texel;
                isDistant = true;
            }
        }

        vec2 uv = (vec2(nearest) + 0.5 - avel_jitter) / avel_inputSize;
        vec4 view = (isDistant ? avel_distantInverseProjection : avel_inverseProjection)
                * vec4(uv * 2.0 - 1.0, nearestDepth * 2.0 - 1.0, 1.0);
        view /= view.w;
        vec4 previous = avel_viewReprojection * view;
        motion = previous.xy / previous.w * 0.5 + 0.5 - uv;
        vec4 sway = texelFetch(avel_sway, nearest, 0);
        if (!isDistant && (nearestDepth <= texelFetch(avel_depthTerrain, nearest, 0).r + DEPTH_EPSILON || ownsSway(sway, -view.z))) {
            motion -= sway.xy;
        }
    }
    vec2 historyUv = (vec2(texel) + 0.5) / avel_inputSize + motion;
    if (any(lessThan(historyUv, vec2(0.0))) || any(greaterThan(historyUv, vec2(1.0)))) {
        store(texel, current);
        return;
    }

    vec3 mean = sum / 9.0;
    vec3 deviation = sqrt(max(squares / 9.0 - mean * mean, vec3(0.0)));
    float motionPixels = length(motion * avel_inputSize);
    float blend = mix(BLEND_STILL, BLEND_MOVING, clamp(motionPixels / MOVING_PIXELS, 0.0, 1.0));
    vec3 extent = deviation * CLIP_GAMMA;
    vec4 cycle = vec4(0.0);
    float state;
    vec3 resolved;
    vec3 raw;
    if (motionPixels < STILL_PIXELS) {
        // A still pixel of an unchanged scene sees the same samples every jitter cycle, so it shows their exact mean once
        // a cycle repeats the last one, or right after the first, and holds it until a sample leaves the deviation that
        // cycle had. Exponential blending of the same samples keeps stepping on thin lines hit in a few phases.
        ivec2 historyTexel = ivec2(historyUv * avel_inputSize);
        vec4 previousHistory = texelFetch(avel_previousHistory, historyTexel, 0);
        raw = previousHistory.rgb;
        float change = maxComponent(abs(current - raw));
        state = abs(previousHistory.a) >= MOVING_STATE ? 0.0 : previousHistory.a;
        bool isLocked = state > 0.0;
        if (isLocked && change > state - 1.0 + CHANGE_TOLERANCE) {
            state = -1.0 - luma(raw);
            isLocked = false;
        }
        vec4 previousCycle = texelFetch(avel_previousCycle, historyTexel, 0);
        float samples = floor(previousCycle.a) + 1.0;
        float spread = max(fract(previousCycle.a), change);
        cycle = vec4(previousCycle.rgb + current, samples + min(spread, MAX_SPREAD));
        if (samples >= avel_stillAccumulation) {
            vec3 cycleMean = cycle.rgb / samples;
            float cycleLuma = luma(cycleMean);
            float previousLuma = isLocked ? luma(raw) : -1.0 - state;
            cycle = vec4(0.0);
            if (state == 0.0 || abs(cycleLuma - previousLuma) <= MEAN_TOLERANCE) {
                // The deviations were taken against the shown colour; against the mean they grow by the distance between the two.
                state = 1.0 + min(spread + maxComponent(abs(cycleMean - raw)), MAX_SPREAD);
                resolved = cycleMean;
            } else {
                state = -1.0 - cycleLuma;
                resolved = mix(clipHistory(raw, mean, extent), current, blend);
            }
        } else if (isLocked) {
            resolved = raw;
        } else {
            resolved = mix(clipHistory(raw, mean, extent), current, blend);
        }
    } else {
        // A moving pixel whose luma keeps reversing around its history is a thin feature under the jitter. Below
        // SLOW_PIXELS its history is kept unclipped and blended slowly, since clipping it in the frames that miss the
        // feature makes it crawl. A reversal restores full confidence; a change that keeps its sign drains it over a cycle.
        raw = texture(avel_previousHistory, historyUv).rgb;
        float alternation = texelFetch(avel_previousHistory, ivec2(historyUv * avel_inputSize), 0).a;
        alternation = abs(alternation) >= MOVING_STATE ? alternation : 0.0;
        float confidence = max(abs(alternation) - MOVING_STATE, 0.0);
        float lumaChange = luma(current) - luma(raw);
        if (abs(lumaChange) > LUMA_DEADZONE) {
            float direction = sign(lumaChange);
            bool isReversed = alternation != 0.0 && direction != sign(alternation);
            confidence = isReversed ? 1.0 : max(confidence - 1.0 / (avel_stillAccumulation + 1.0), 0.0);
            alternation = direction * (MOVING_STATE + confidence);
        }
        state = alternation;
        float slowness = confidence * (1.0 - smoothstep(0.0, SLOW_PIXELS, motionPixels));
        resolved = mix(mix(clipHistory(raw, mean, extent), raw, slowness), current, mix(blend, SLOW_BLEND, slowness));
    }
    avel_history = vec4(resolved, state);
    avel_cycle = cycle;
    avel_fragColor = vec4(avel_sharpness > 0.0 ? clamp(resolved + sharpening(raw, historyUv), 0.0, 1.0) : resolved, 1.0);
}

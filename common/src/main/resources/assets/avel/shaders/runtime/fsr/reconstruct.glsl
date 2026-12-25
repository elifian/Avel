#version 150

uniform sampler2D avel_color;
uniform sampler2D avel_depth;
uniform sampler2D avel_depthSolid;
uniform sampler2D avel_depthTerrain;
uniform sampler2D avel_sway;
uniform sampler2D avel_distantDepth;
uniform sampler2D avel_previousMotion;
uniform sampler2D avel_previousLumas;
uniform bool avel_hasDistantDepth;
uniform float avel_hasHistory;
uniform mat4 avel_viewReprojection;
uniform mat4 avel_inverseProjection;
uniform mat4 avel_distantInverseProjection;
uniform vec2 avel_inputSize;
uniform vec2 avel_jitter;

out vec4 avel_motion;
// Reactive mask, luma instability, thin feature confidence, disocclusion.
out vec4 avel_reactive;
out vec4 avel_lumaHistory;

const float HAND_DEPTH = 0.56;
const float SKY_DEPTH = 1.0;
const float SKY_DISTANCE = 6.0e4;
const float DEPTH_EPSILON = 1.0e-5;
const float SWAY_DISTANCE_TOLERANCE = 0.01;
const float HAND_REACTIVE = 0.8;
const float ENTITY_REACTIVE = 0.6;
const float TRANSLUCENT_REACTIVE = 0.4;
const vec3 LUMA_WEIGHTS = vec3(0.25, 0.5, 0.25);
const float LUMA_DISOCCLUSION = 0.06;
const float DEPTH_CLIP_START = 0.02;
const float DEPTH_CLIP_END = 0.06;
const vec2 VELOCITY_SCALE = vec2(3840.0, 2160.0);
const float STABLE_VELOCITY = 20.0;
const float THIN_FEATURE_SIMILARITY = 0.9;
const int NUCLEUS = 4;
const uint UPPER_LEFT = 0x1Bu;
const uint UPPER_RIGHT = 0x36u;
const uint LOWER_LEFT = 0xD8u;
const uint LOWER_RIGHT = 0x1B0u;

float minOverMax(float first, float second, float bothZero) {
    float largest = max(first, second);
    return largest > 0.0 ? min(first, second) / largest : bothZero;
}

// Terrain depth is copied before entities, Flywheel and mod geometry draw; their sway proves it belongs to the visible
// surface by its distance tag (fragment_main_sway_motion.glsl).
bool ownsSway(vec4 sway, float distance) {
    return sway.z > 0.0 && abs(sway.z - distance) <= distance * SWAY_DISTANCE_TOLERANCE;
}

bool isInsideScreen(vec2 uv) {
    return all(greaterThanEqual(uv, vec2(0.0))) && all(lessThanEqual(uv, vec2(1.0)));
}

// 1 where the surface lies behind everything the previous frame saw around its previous position. Compares with each
// texel's own distance, not the dilated one, so a sub-pixel feature the jitter misses does not count as an occluder.
float disocclusion(ivec2 previousTexel, float expectedPrevious) {
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    float farthest = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            farthest = max(farthest, texelFetch(avel_previousMotion, clamp(previousTexel + ivec2(x, y), ivec2(0), maxTexel), 0).w);
        }
    }
    return smoothstep(DEPTH_CLIP_START, DEPTH_CLIP_END, (expectedPrevious - farthest) / expectedPrevious);
}

float lumaInstability(float luma, vec4 history, vec2 motion) {
    float similarity = minOverMax(luma, history.x, 1.0);
    if (similarity >= 1.0 || history.z <= 0.0) return 0.0;
    float difference = luma - history.x;
    float maxSimilarity = similarity;
    for (int index = 1; index < 4; index++) {
        if (sign(difference) == sign(luma - history[index])) maxSimilarity = max(maxSimilarity, minOverMax(luma, history[index], 0.0));
    }
    if (maxSimilarity <= similarity) return 0.0;
    return 1.0 - clamp(length(motion * VELOCITY_SCALE) / STABLE_VELOCITY, 0.0, 1.0);
}

float thinFeatureConfidence(float lumas[9]) {
    float lumaMin = lumas[0];
    float lumaMax = lumas[0];
    for (int index = 1; index < 9; index++) {
        lumaMin = min(lumaMin, lumas[index]);
        lumaMax = max(lumaMax, lumas[index]);
    }
    float range = lumaMax - lumaMin;
    if (range <= 1.0e-5) return 0.0;
    float nucleus = lumas[NUCLEUS];
    uint similar = 1u << NUCLEUS;
    float dissimilarMin = 1.0e4;
    float dissimilarMax = -1.0e4;
    for (int index = 0; index < 9; index++) {
        if (index == NUCLEUS) continue;
        if (abs(lumas[index] - nucleus) / range < THIN_FEATURE_SIMILARITY) {
            similar |= 1u << index;
        } else {
            dissimilarMin = min(dissimilarMin, lumas[index]);
            dissimilarMax = max(dissimilarMax, lumas[index]);
        }
    }
    if (nucleus <= dissimilarMax && nucleus >= dissimilarMin) return 0.0;
    if ((similar & UPPER_LEFT) == UPPER_LEFT || (similar & UPPER_RIGHT) == UPPER_RIGHT) return 0.0;
    if ((similar & LOWER_LEFT) == LOWER_LEFT || (similar & LOWER_RIGHT) == LOWER_RIGHT) return 0.0;
    return 1.0 - lumaMin / max(lumaMax, 1.0e-5);
}

// motion: uv motion, distance of the nearest surface around, distance of the texel's own surface.
void store(ivec2 texel, vec4 motion, float expectedPrevious, float reactive) {
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    float lumas[9];
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            lumas[(y + 1) * 3 + x + 1] = dot(texelFetch(avel_color, clamp(texel + ivec2(x, y), ivec2(0), maxTexel), 0).rgb, LUMA_WEIGHTS);
        }
    }
    float luma = lumas[NUCLEUS];
    vec2 previousUv = (vec2(texel) + 0.5) / avel_inputSize + motion.xy;
    vec4 history = vec4(0.0);
    float hidden = 0.0;
    if (avel_hasHistory > 0.5 && isInsideScreen(previousUv) && expectedPrevious > 0.0) {
        ivec2 previousTexel = ivec2(previousUv * avel_inputSize);
        hidden = disocclusion(previousTexel, expectedPrevious);
        float previousDistance = texelFetch(avel_previousMotion, previousTexel, 0).z;
        if (reactive <= 0.0 && abs(expectedPrevious - previousDistance) <= LUMA_DISOCCLUSION * expectedPrevious) history = texture(avel_previousLumas, previousUv);
    }
    vec4 lumaHistory = vec4(luma, history.xyz);
    vec4 reactiveMasks = vec4(reactive, lumaInstability(luma, history, motion.xy), thinFeatureConfidence(lumas) * (1.0 - reactive), hidden);
    avel_motion = motion;
    avel_reactive = reactiveMasks;
    avel_lumaHistory = lumaHistory;
}

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    float depth = texelFetch(avel_depth, texel, 0).r;
    // The hand ignores the camera: its texels move only by the hand's own pose motion (vertex_main_sway_entity_motion.glsl),
    // and the world around it keeps the world's motion instead of the hand's. A hand drawn without a known pose (a mod's
    // own first-person renderer, an item swap) takes the hand's mark instead.
    if (depth < HAND_DEPTH) {
        vec4 sway = texelFetch(avel_sway, texel, 0);
        if (sway.z > 0.0) store(texel, vec4(-sway.xy, sway.z, sway.z), sway.z, 0.0);
        else store(texel, vec4(0.0), 0.0, HAND_REACTIVE);
        return;
    }
    float nearestDepth = SKY_DEPTH;
    ivec2 nearest = texel;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
            float sampleDepth = texelFetch(avel_depth, sampleTexel, 0).r;
            if (sampleDepth < nearestDepth && sampleDepth >= HAND_DEPTH) {
                nearestDepth = sampleDepth;
                nearest = sampleTexel;
            }
        }
    }
    bool isDistant = false;
    if (nearestDepth >= SKY_DEPTH && avel_hasDistantDepth) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
                float sampleDepth = texelFetch(avel_distantDepth, sampleTexel, 0).r;
                if (sampleDepth < nearestDepth) {
                    nearestDepth = sampleDepth;
                    nearest = sampleTexel;
                    isDistant = true;
                }
            }
        }
    }

    float solidDepth = texelFetch(avel_depthSolid, texel, 0).r;
    float terrainDepth = texelFetch(avel_depthTerrain, texel, 0).r;
    float reactive = 0.0;
    if (depth < solidDepth - DEPTH_EPSILON) {
        reactive = TRANSLUCENT_REACTIVE;
    }
    if (solidDepth < terrainDepth - DEPTH_EPSILON || texelFetch(avel_sway, texel, 0).z < 0.0) {
        reactive = max(reactive, ENTITY_REACTIVE);
    }

    vec2 uv = (vec2(nearest) + 0.5 - avel_jitter) / avel_inputSize;
    vec4 ndc = vec4(uv * 2.0 - 1.0, nearestDepth * 2.0 - 1.0, 1.0);
    vec4 view = (isDistant ? avel_distantInverseProjection : avel_inverseProjection) * ndc;
    view /= view.w;
    vec4 previous = avel_viewReprojection * view;
    vec2 motion = previous.xy / previous.w * 0.5 + 0.5 - uv;
    vec4 sway = texelFetch(avel_sway, nearest, 0);
    if (!isDistant && (nearestDepth <= texelFetch(avel_depthTerrain, nearest, 0).r + DEPTH_EPSILON || ownsSway(sway, -view.z))) {
        motion -= sway.xy;
    }
    bool isSky = nearestDepth >= SKY_DEPTH;
    float distance = isSky ? SKY_DISTANCE : -view.z;
    float expectedPrevious = isSky ? SKY_DISTANCE : previous.w;
    float ownDistance = distance;
    if (texel != nearest) {
        bool isOwnDistant = depth >= SKY_DEPTH && avel_hasDistantDepth;
        float ownDepth = isOwnDistant ? texelFetch(avel_distantDepth, texel, 0).r : depth;
        vec4 ownView = (isOwnDistant ? avel_distantInverseProjection : avel_inverseProjection) * vec4(((vec2(texel) + 0.5 - avel_jitter) / avel_inputSize) * 2.0 - 1.0, ownDepth * 2.0 - 1.0, 1.0);
        ownDistance = ownDepth >= SKY_DEPTH ? SKY_DISTANCE : -ownView.z / ownView.w;
    }
    store(texel, vec4(motion, distance, ownDistance), expectedPrevious, reactive);
}

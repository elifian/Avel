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

#ifdef AVEL_COMPUTE
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) writeonly uniform image2D avel_motionImage;
layout(rgba8, binding = 1) writeonly uniform image2D avel_reactiveImage;
layout(rgba8, binding = 3) writeonly uniform image2D avel_lumaHistoryImage;
#ifdef AVEL_SCATTERED_DEPTH
layout(r32ui, binding = 2) writeonly uniform uimage2D avel_previousDepthImage;
#endif
#else
out vec4 avel_motion;
out vec4 avel_reactive;
out vec4 avel_lumaHistory;
#ifdef AVEL_SCATTERED_DEPTH
out uint avel_previousDepthClear;
#endif
#endif
#ifdef AVEL_SCATTERED_DEPTH
const uint FAR_DISTANCE_BITS = 0x7F7FFFFFu;
#endif

const float HAND_DEPTH = 0.56;
const float SKY_DEPTH = 1.0;
const float SKY_DISTANCE = 6.0e4;
const float DEPTH_EPSILON = 1.0e-5;
const float HAND_REACTIVE = 0.8;
const float ENTITY_REACTIVE = 0.6;
const float TRANSLUCENT_REACTIVE = 0.4;
const vec3 LUMA_WEIGHTS = vec3(0.25, 0.5, 0.25);
const float LUMA_DISOCCLUSION = 0.06;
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

vec4 previousLumas(ivec2 texel, vec4 motion, float reactive) {
    vec2 previousUv = (vec2(texel) + 0.5) / avel_inputSize + motion.xy;
    bool isInside = all(greaterThanEqual(previousUv, vec2(0.0))) && all(lessThanEqual(previousUv, vec2(1.0)));
    if (avel_hasHistory < 0.5 || !isInside || reactive > 0.0) return vec4(0.0);
    float previousDistance = texelFetch(avel_previousMotion, ivec2(previousUv * avel_inputSize), 0).z;
    if (abs(motion.w - previousDistance) > LUMA_DISOCCLUSION * motion.w) return vec4(0.0);
    return texture(avel_previousLumas, previousUv);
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

void store(ivec2 texel, vec4 motion, float reactive) {
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    float lumas[9];
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            lumas[(y + 1) * 3 + x + 1] = dot(texelFetch(avel_color, clamp(texel + ivec2(x, y), ivec2(0), maxTexel), 0).rgb, LUMA_WEIGHTS);
        }
    }
    float luma = lumas[NUCLEUS];
    vec4 history = previousLumas(texel, motion, reactive);
    vec4 lumaHistory = vec4(luma, history.xyz);
    vec4 reactiveMasks = vec4(reactive, lumaInstability(luma, history, motion.xy), thinFeatureConfidence(lumas) * (1.0 - reactive), 0.0);
#ifdef AVEL_COMPUTE
    imageStore(avel_motionImage, texel, motion);
    imageStore(avel_reactiveImage, texel, reactiveMasks);
    imageStore(avel_lumaHistoryImage, texel, lumaHistory);
#ifdef AVEL_SCATTERED_DEPTH
    imageStore(avel_previousDepthImage, texel, uvec4(FAR_DISTANCE_BITS));
#endif
#else
    avel_motion = motion;
    avel_reactive = reactiveMasks;
    avel_lumaHistory = lumaHistory;
#ifdef AVEL_SCATTERED_DEPTH
    avel_previousDepthClear = FAR_DISTANCE_BITS;
#endif
#endif
}

void main() {
#ifdef AVEL_COMPUTE
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(texel, ivec2(avel_inputSize)))) {
        return;
    }
#else
    ivec2 texel = ivec2(gl_FragCoord.xy);
#endif
    ivec2 maxTexel = ivec2(avel_inputSize) - 1;
    float nearestDepth = SKY_DEPTH;
    ivec2 nearest = texel;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
            float depth = texelFetch(avel_depth, sampleTexel, 0).r;
            if (depth < nearestDepth) {
                nearestDepth = depth;
                nearest = sampleTexel;
            }
        }
    }
    bool isDistant = false;
    if (nearestDepth >= SKY_DEPTH && avel_hasDistantDepth) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
                float depth = texelFetch(avel_distantDepth, sampleTexel, 0).r;
                if (depth < nearestDepth) {
                    nearestDepth = depth;
                    nearest = sampleTexel;
                    isDistant = true;
                }
            }
        }
    }

    float depth = texelFetch(avel_depth, texel, 0).r;
    float solidDepth = texelFetch(avel_depthSolid, texel, 0).r;
    float terrainDepth = texelFetch(avel_depthTerrain, texel, 0).r;
    float reactive = 0.0;
    if (depth < solidDepth - DEPTH_EPSILON) {
        reactive = TRANSLUCENT_REACTIVE;
    }
    if (solidDepth < terrainDepth - DEPTH_EPSILON || texelFetch(avel_sway, texel, 0).z > 0.5) {
        reactive = max(reactive, ENTITY_REACTIVE);
    }

    if (nearestDepth < HAND_DEPTH) {
        store(texel, vec4(0.0), HAND_REACTIVE);
        return;
    }
    vec2 uv = (vec2(nearest) + 0.5 - avel_jitter) / avel_inputSize;
    vec4 ndc = vec4(uv * 2.0 - 1.0, nearestDepth * 2.0 - 1.0, 1.0);
    vec4 view = (isDistant ? avel_distantInverseProjection : avel_inverseProjection) * ndc;
    view /= view.w;
    vec4 previous = avel_viewReprojection * view;
    vec2 motion = previous.xy / previous.w * 0.5 + 0.5 - uv;
    if (!isDistant && nearestDepth <= texelFetch(avel_depthTerrain, nearest, 0).r + DEPTH_EPSILON) {
        motion -= texelFetch(avel_sway, nearest, 0).xy;
    }
    bool isSky = nearestDepth >= SKY_DEPTH;
    float distance = isSky ? SKY_DISTANCE : -view.z;
    float expectedPrevious = isSky ? SKY_DISTANCE : previous.w;
    store(texel, vec4(motion, distance, expectedPrevious), reactive);
}

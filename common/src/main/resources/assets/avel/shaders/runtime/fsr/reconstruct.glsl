#version 150

uniform sampler2D avel_color;
uniform sampler2D avel_depth;
uniform sampler2D avel_depthSolid;
uniform sampler2D avel_depthTerrain;
uniform sampler2D avel_sway;
uniform sampler2D avel_distantDepth;
uniform bool avel_hasDistantDepth;
uniform mat4 avel_viewReprojection;
uniform mat4 avel_inverseProjection;
uniform mat4 avel_distantInverseProjection;
uniform vec2 avel_inputSize;
uniform vec2 avel_jitter;

#ifdef AVEL_COMPUTE
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) writeonly uniform image2D avel_motionImage;
layout(r8, binding = 1) writeonly uniform image2D avel_reactiveImage;
#ifdef AVEL_SCATTERED_DEPTH
layout(r32ui, binding = 2) writeonly uniform uimage2D avel_previousDepthImage;
#endif
#else
out vec4 avel_motion;
out vec4 avel_reactive;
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

void store(ivec2 texel, vec4 motion, float reactive) {
#ifdef AVEL_COMPUTE
    imageStore(avel_motionImage, texel, motion);
    imageStore(avel_reactiveImage, texel, vec4(reactive));
#ifdef AVEL_SCATTERED_DEPTH
    imageStore(avel_previousDepthImage, texel, uvec4(FAR_DISTANCE_BITS));
#endif
#else
    avel_motion = motion;
    avel_reactive = vec4(reactive);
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
    if (solidDepth < terrainDepth - DEPTH_EPSILON) {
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

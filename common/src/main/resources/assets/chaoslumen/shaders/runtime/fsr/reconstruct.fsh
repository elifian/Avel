#version 150

uniform sampler2D lumen_color;
uniform sampler2D lumen_depth;
uniform sampler2D lumen_depthSolid;
uniform sampler2D lumen_depthTerrain;
uniform sampler2D lumen_sway;
uniform sampler2D lumen_distantDepth;
uniform bool lumen_hasDistantDepth;
uniform mat4 lumen_viewReprojection;
uniform mat4 lumen_inverseProjection;
uniform mat4 lumen_distantInverseProjection;
uniform vec2 lumen_inputSize;
uniform vec2 lumen_jitter;

out vec4 lumen_motion;
out vec4 lumen_reactive;
#ifdef LUMEN_SCATTERED_DEPTH
out uint lumen_previousDepthClear;
const uint FAR_DISTANCE_BITS = 0x7F7FFFFFu;
#endif

const float HAND_DEPTH = 0.56;
const float SKY_DEPTH = 1.0;
const float SKY_DISTANCE = 6.0e4;
const float DEPTH_EPSILON = 1.0e-5;
const float HAND_REACTIVE = 0.8;
const float ENTITY_REACTIVE = 0.6;
const float TRANSLUCENT_REACTIVE = 0.4;

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    ivec2 maxTexel = ivec2(lumen_inputSize) - 1;
    float nearestDepth = SKY_DEPTH;
    ivec2 nearest = texel;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
            float depth = texelFetch(lumen_depth, sampleTexel, 0).r;
            if (depth < nearestDepth) {
                nearestDepth = depth;
                nearest = sampleTexel;
            }
        }
    }
    bool isDistant = false;
    if (nearestDepth >= SKY_DEPTH && lumen_hasDistantDepth) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
                float depth = texelFetch(lumen_distantDepth, sampleTexel, 0).r;
                if (depth < nearestDepth) {
                    nearestDepth = depth;
                    nearest = sampleTexel;
                    isDistant = true;
                }
            }
        }
    }

    float depth = texelFetch(lumen_depth, texel, 0).r;
    float solidDepth = texelFetch(lumen_depthSolid, texel, 0).r;
    float terrainDepth = texelFetch(lumen_depthTerrain, texel, 0).r;
    float reactive = 0.0;
    if (depth < solidDepth - DEPTH_EPSILON) {
        reactive = TRANSLUCENT_REACTIVE;
    }
    if (solidDepth < terrainDepth - DEPTH_EPSILON) {
        reactive = max(reactive, ENTITY_REACTIVE);
    }

#ifdef LUMEN_SCATTERED_DEPTH
    lumen_previousDepthClear = FAR_DISTANCE_BITS;
#endif
    if (nearestDepth < HAND_DEPTH) {
        lumen_motion = vec4(0.0);
        lumen_reactive = vec4(HAND_REACTIVE);
        return;
    }
    vec2 uv = (vec2(nearest) + 0.5 - lumen_jitter) / lumen_inputSize;
    vec4 ndc = vec4(uv * 2.0 - 1.0, nearestDepth * 2.0 - 1.0, 1.0);
    vec4 view = (isDistant ? lumen_distantInverseProjection : lumen_inverseProjection) * ndc;
    view /= view.w;
    vec4 previous = lumen_viewReprojection * view;
    vec2 motion = previous.xy / previous.w * 0.5 + 0.5 - uv;
    if (!isDistant && nearestDepth <= texelFetch(lumen_depthTerrain, nearest, 0).r + DEPTH_EPSILON) {
        motion -= texelFetch(lumen_sway, nearest, 0).xy;
    }
    bool isSky = nearestDepth >= SKY_DEPTH;
    float distance = isSky ? SKY_DISTANCE : -view.z;
    float expectedPrevious = isSky ? SKY_DISTANCE : previous.w;
    lumen_motion = vec4(motion, distance, expectedPrevious);
    lumen_reactive = vec4(reactive);
}

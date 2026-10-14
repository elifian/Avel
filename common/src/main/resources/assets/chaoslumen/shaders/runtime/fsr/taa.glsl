#version 150

uniform sampler2D lumen_color;
uniform sampler2D lumen_depth;
uniform sampler2D lumen_depthTerrain;
uniform sampler2D lumen_sway;
uniform sampler2D lumen_distantDepth;
uniform sampler2D lumen_history;
uniform bool lumen_hasDistantDepth;
uniform float lumen_hasHistory;
uniform mat4 lumen_viewReprojection;
uniform mat4 lumen_inverseProjection;
uniform mat4 lumen_distantInverseProjection;
uniform vec2 lumen_inputSize;
uniform vec2 lumen_jitter;

#ifdef LUMEN_COMPUTE
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) writeonly uniform image2D lumen_output;
#else
out vec4 lumen_fragColor;
#endif

const float HAND_DEPTH = 0.56;
const float SKY_DEPTH = 1.0;
const float DEPTH_EPSILON = 1.0e-5;
const float CLIP_GAMMA = 1.25;
const float BLEND_STILL = 0.1;
const float BLEND_MOVING = 0.3;
const float MOVING_PIXELS = 4.0;

vec3 toYCoCg(vec3 color) {
    return vec3(dot(color, vec3(0.25, 0.5, 0.25)), dot(color, vec3(0.5, 0.0, -0.5)),
            dot(color, vec3(-0.25, 0.5, -0.25)));
}

vec3 fromYCoCg(vec3 color) {
    return vec3(color.x + color.y - color.z, color.x + color.z, color.x - color.y - color.z);
}

vec3 clipToBox(vec3 history, vec3 center, vec3 extent) {
    vec3 offset = history - center;
    vec3 scaled = abs(offset / max(extent, vec3(1.0e-4)));
    float largest = max(scaled.x, max(scaled.y, scaled.z));
    return largest > 1.0 ? center + offset / largest : history;
}

void store(ivec2 texel, vec4 color) {
#ifdef LUMEN_COMPUTE
    imageStore(lumen_output, texel, color);
#else
    lumen_fragColor = color;
#endif
}

void main() {
#ifdef LUMEN_COMPUTE
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(texel, ivec2(lumen_inputSize)))) {
        return;
    }
#else
    ivec2 texel = ivec2(gl_FragCoord.xy);
#endif
    ivec2 maxTexel = ivec2(lumen_inputSize) - 1;
    vec3 current = texelFetch(lumen_color, texel, 0).rgb;
    vec3 sum = vec3(0.0);
    vec3 squares = vec3(0.0);
    float nearestDepth = SKY_DEPTH;
    ivec2 nearest = texel;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 sampleTexel = clamp(texel + ivec2(x, y), ivec2(0), maxTexel);
            vec3 neighbor = toYCoCg(texelFetch(lumen_color, sampleTexel, 0).rgb);
            sum += neighbor;
            squares += neighbor * neighbor;
            float depth = texelFetch(lumen_depth, sampleTexel, 0).r;
            if (depth < nearestDepth) {
                nearestDepth = depth;
                nearest = sampleTexel;
            }
        }
    }
    if (lumen_hasHistory < 0.5 || nearestDepth < HAND_DEPTH) {
        store(texel, vec4(current, 1.0));
        return;
    }
    bool isDistant = false;
    if (nearestDepth >= SKY_DEPTH && lumen_hasDistantDepth) {
        float distantDepth = texelFetch(lumen_distantDepth, texel, 0).r;
        if (distantDepth < SKY_DEPTH) {
            nearestDepth = distantDepth;
            nearest = texel;
            isDistant = true;
        }
    }

    vec2 uv = (vec2(nearest) + 0.5 - lumen_jitter) / lumen_inputSize;
    vec4 view = (isDistant ? lumen_distantInverseProjection : lumen_inverseProjection)
            * vec4(uv * 2.0 - 1.0, nearestDepth * 2.0 - 1.0, 1.0);
    view /= view.w;
    vec4 previous = lumen_viewReprojection * view;
    vec2 motion = previous.xy / previous.w * 0.5 + 0.5 - uv;
    if (!isDistant && nearestDepth <= texelFetch(lumen_depthTerrain, nearest, 0).r + DEPTH_EPSILON) {
        motion -= texelFetch(lumen_sway, nearest, 0).xy;
    }
    vec2 historyUv = (vec2(texel) + 0.5) / lumen_inputSize + motion;
    if (any(lessThan(historyUv, vec2(0.0))) || any(greaterThan(historyUv, vec2(1.0)))) {
        store(texel, vec4(current, 1.0));
        return;
    }

    vec3 mean = sum / 9.0;
    vec3 deviation = sqrt(max(squares / 9.0 - mean * mean, vec3(0.0)));
    vec3 history = toYCoCg(texture(lumen_history, historyUv).rgb);
    history = fromYCoCg(clipToBox(history, mean, deviation * CLIP_GAMMA));
    float blend = mix(BLEND_STILL, BLEND_MOVING, clamp(length(motion * lumen_inputSize) / MOVING_PIXELS, 0.0, 1.0));
    store(texel, vec4(mix(history, current, blend), 1.0));
}

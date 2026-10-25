#version 150

uniform sampler2D avel_source;
uniform float avel_sharpness;

out vec4 avel_fragColor;

const float LOBE_LIMIT = 0.25 - 1.0 / 16.0;
const vec3 LUMA = vec3(0.5, 1.0, 0.5);

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 e = texelFetch(avel_source, p, 0).rgb;
    if (avel_sharpness <= 0.0) {
        avel_fragColor = vec4(max(e, vec3(0.0)), 1.0);
        return;
    }
    ivec2 maxTexel = textureSize(avel_source, 0) - 1;
    vec3 b = texelFetch(avel_source, clamp(p + ivec2(0, -1), ivec2(0), maxTexel), 0).rgb;
    vec3 d = texelFetch(avel_source, clamp(p + ivec2(-1, 0), ivec2(0), maxTexel), 0).rgb;
    vec3 f = texelFetch(avel_source, clamp(p + ivec2(1, 0), ivec2(0), maxTexel), 0).rgb;
    vec3 h = texelFetch(avel_source, clamp(p + ivec2(0, 1), ivec2(0), maxTexel), 0).rgb;

    vec3 minRing = min(min(b, d), min(f, h));
    vec3 maxRing = max(max(b, d), max(f, h));
    vec3 hitMin = min(minRing, e) / (4.0 * maxRing + 1.0e-5);
    vec3 hitMax = (1.0 - max(maxRing, e)) / (4.0 * minRing - 4.0 - 1.0e-5);
    vec3 lobes = max(-hitMin, hitMax);
    float lobe = max(-LOBE_LIMIT, min(max(lobes.r, max(lobes.g, lobes.b)), 0.0)) * avel_sharpness;

    vec4 ringLuma = vec4(dot(b, LUMA), dot(d, LUMA), dot(f, LUMA), dot(h, LUMA));
    float lumaE = dot(e, LUMA);
    float lumaMin = min(lumaE, min(min(ringLuma.x, ringLuma.y), min(ringLuma.z, ringLuma.w)));
    float lumaMax = max(lumaE, max(max(ringLuma.x, ringLuma.y), max(ringLuma.z, ringLuma.w)));
    float noise = abs(dot(ringLuma, vec4(0.25)) - lumaE) / max(lumaMax - lumaMin, 1.0e-5);
    lobe *= 1.0 - 0.5 * clamp(noise, 0.0, 1.0);

    vec3 color = (lobe * (b + d + f + h) + e) / (4.0 * lobe + 1.0);
    avel_fragColor = vec4(max(color, vec3(0.0)), 1.0);
}

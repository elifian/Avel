#version 150

uniform sampler2D avel_cachedDepth;
uniform sampler2D avel_cachedOpaqueDepth;
AVEL_CACHED_COLORS

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(avel_cachedDepth, texel, 0).r;
    if (depth >= texelFetch(avel_cachedOpaqueDepth, texel, 0).r) {
        discard;
    }
    gl_FragDepth = depth;
AVEL_CACHED_COLOR_WRITES
}

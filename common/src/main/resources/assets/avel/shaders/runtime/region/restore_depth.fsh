#version 150

uniform sampler2D avel_saved;
uniform sampler2D avel_mask;

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    if (texelFetch(avel_mask, texel, 0).r > 0.5) discard;
    gl_FragDepth = texelFetch(avel_saved, texel, 0).r;
}

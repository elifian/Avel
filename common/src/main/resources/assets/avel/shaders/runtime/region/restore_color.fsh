#version 150

uniform sampler2D avel_saved;
uniform sampler2D avel_mask;

out vec4 avel_fragColor;

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    if (texelFetch(avel_mask, texel, 0).r > 0.5) discard;
    avel_fragColor = texelFetch(avel_saved, texel, 0);
}

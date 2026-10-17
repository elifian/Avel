#version 120

uniform sampler2D avel_screen;
uniform sampler2D avel_glowBlur;

varying vec2 texcoord;

const float GLOW_STRENGTH = 0.8;

void main() {
    vec3 color = texture2D(avel_screen, texcoord).rgb;
    gl_FragData[0] = vec4(color + texture2D(avel_glowBlur, texcoord).rgb * GLOW_STRENGTH, 1.0);
}

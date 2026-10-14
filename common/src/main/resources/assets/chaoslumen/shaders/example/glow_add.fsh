#version 120

uniform sampler2D lumen_screen;
uniform sampler2D chaoslumen_glowBlur;

varying vec2 texcoord;

const float GLOW_STRENGTH = 0.8;

void main() {
    vec3 color = texture2D(lumen_screen, texcoord).rgb;
    gl_FragData[0] = vec4(color + texture2D(chaoslumen_glowBlur, texcoord).rgb * GLOW_STRENGTH, 1.0);
}

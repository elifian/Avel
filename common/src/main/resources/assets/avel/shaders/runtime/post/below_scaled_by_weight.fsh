#version 120

uniform sampler2D avel_screen;
uniform float avelPostWeight;

varying vec2 texcoord;

void main() {
    vec3 below = texture2D(avel_screen, texcoord).rgb;
    gl_FragData[0] = vec4(below * avelPostWeight, 1.0);
}

/* DRAWBUFFERS:0 */

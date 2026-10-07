#version 120

uniform sampler2D lumen_screen;
uniform float lumenPostWeight;

varying vec2 texcoord;

void main() {
    vec3 below = texture2D(lumen_screen, texcoord).rgb;
    gl_FragData[0] = vec4(below * lumenPostWeight, 1.0);
}

/* DRAWBUFFERS:0 */

#version 120

uniform sampler2D lumen_screen;

varying vec2 texcoord;

const vec3 LUMINANCE_WEIGHTS = vec3(0.2126, 0.7152, 0.0722);
const float THRESHOLD = 0.7;
const float KNEE = 0.2;

void main() {
    vec3 color = texture2D(lumen_screen, texcoord).rgb;
    float brightness = dot(color, LUMINANCE_WEIGHTS);
    gl_FragData[0] = vec4(color * smoothstep(THRESHOLD - KNEE, THRESHOLD + KNEE, brightness), 1.0);
}

#version 120

uniform sampler2D chaoslumen_glowBright;
uniform float viewWidth;
uniform float viewHeight;

varying vec2 texcoord;

const int RADIUS = 6;
const float SIGMA = 3.0;
const float QUARTER_TEXELS = 4.0;

void main() {
    vec2 texel = vec2(1.0 / viewWidth, 0.0) * QUARTER_TEXELS;
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    for (int i = -RADIUS; i <= RADIUS; i++) {
        float weight = exp(-float(i * i) / (2.0 * SIGMA * SIGMA));
        sum += texture2D(chaoslumen_glowBright, texcoord + texel * float(i)).rgb * weight;
        weights += weight;
    }
    gl_FragData[0] = vec4(sum / weights, 1.0);
}

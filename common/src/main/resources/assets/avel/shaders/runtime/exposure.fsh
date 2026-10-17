#version 120

uniform float avelExposure;

void main() {
    bool isBrightening = avelExposure > 1.0;
    float blendFactor = isBrightening ? avelExposure - 1.0 : avelExposure;
    gl_FragData[0] = vec4(vec3(blendFactor), 1.0);
}

/* DRAWBUFFERS:0 */

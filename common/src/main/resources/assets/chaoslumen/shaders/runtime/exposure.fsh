#version 120

uniform float lumenExposure;

void main() {
    bool isBrightening = lumenExposure > 1.0;
    float blendFactor = isBrightening ? lumenExposure - 1.0 : lumenExposure;
    gl_FragData[0] = vec4(vec3(blendFactor), 1.0);
}

/* DRAWBUFFERS:0 */

#version 120

uniform sampler2D avel_skyOverride;
uniform sampler2D depthtex0;
uniform sampler2D avel_geometryDepth;

varying vec2 texcoord;

void main() {
    bool isCoveredByGeometry = texture2D(depthtex0, texcoord).r < 1.0
            || texture2D(avel_geometryDepth, texcoord).r < 1.0;
    if (isCoveredByGeometry) {
        discard;
    }
    gl_FragData[0] = texture2D(avel_skyOverride, texcoord);
}

/* DRAWBUFFERS:0 */

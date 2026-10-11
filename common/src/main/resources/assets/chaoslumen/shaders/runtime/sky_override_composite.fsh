#version 120

uniform sampler2D lumen_skyOverride;
uniform sampler2D depthtex0;
uniform sampler2D lumen_geometryDepth;

varying vec2 texcoord;

void main() {
    bool isCoveredByGeometry = texture2D(depthtex0, texcoord).r < 1.0
            || texture2D(lumen_geometryDepth, texcoord).r < 1.0;
    if (isCoveredByGeometry) {
        discard;
    }
    gl_FragData[0] = texture2D(lumen_skyOverride, texcoord);
}

/* DRAWBUFFERS:0 */

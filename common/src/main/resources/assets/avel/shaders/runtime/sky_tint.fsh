#version 120

uniform sampler2D depthtex0;
uniform sampler2D avel_geometryDepth;
uniform vec4 avelSkyTint;

varying vec2 texcoord;

void main() {
    bool isCoveredByGeometry = texture2D(depthtex0, texcoord).r < 1.0
            || texture2D(avel_geometryDepth, texcoord).r < 1.0;
    if (isCoveredByGeometry) {
        discard;
    }
    vec3 hue = avelSkyTint.rgb / max(max(avelSkyTint.r, max(avelSkyTint.g, avelSkyTint.b)), 1.0e-4);
    gl_FragData[0] = vec4(mix(vec3(1.0), hue, 0.75 * avelSkyTint.a), 1.0);
}

/* DRAWBUFFERS:0 */

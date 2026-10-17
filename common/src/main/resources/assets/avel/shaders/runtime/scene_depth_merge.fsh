#version 120

uniform sampler2D avel_mainDepth0;
uniform sampler2D avel_mainDepth1;
uniform sampler2D avel_mainDepth2;
uniform sampler2D avel_geometryDepth;
uniform sampler2D avel_geometryOpaqueDepth;
uniform vec4 avelSceneDepthPlanes;

varying vec2 texcoord;

float linearDepth(float depth, float near, float far) {
    float ndc = depth * 2.0 - 1.0;
    return 2.0 * near * far / (far + near - ndc * (far - near));
}

float sceneDepth(float main, float geometry) {
    float near = avelSceneDepthPlanes.x;
    float far = max(avelSceneDepthPlanes.y, avelSceneDepthPlanes.w);
    float distance = far;
    if (main < 1.0) {
        distance = linearDepth(main, near, avelSceneDepthPlanes.y);
    }
    if (geometry < 1.0) {
        distance = min(distance, linearDepth(geometry, avelSceneDepthPlanes.z, avelSceneDepthPlanes.w));
    }
    if (main >= 1.0 && geometry >= 1.0) {
        return 1.0;
    }
    return 0.5 * ((far + near) / (far - near) - 2.0 * far * near / ((far - near) * distance)) + 0.5;
}

void main() {
    float geometry = texture2D(avel_geometryDepth, texcoord).r;
    gl_FragData[0] = vec4(sceneDepth(texture2D(avel_mainDepth0, texcoord).r, geometry));
    gl_FragData[1] = vec4(sceneDepth(texture2D(avel_mainDepth1, texcoord).r, texture2D(avel_geometryOpaqueDepth,
            texcoord).r));
    gl_FragData[2] = vec4(sceneDepth(texture2D(avel_mainDepth2, texcoord).r, geometry));
}

/* DRAWBUFFERS:012 */

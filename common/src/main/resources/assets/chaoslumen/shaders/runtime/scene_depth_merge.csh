#version 430

layout(local_size_x = 8, local_size_y = 8) in;
layout(r32f, binding = 0) writeonly uniform image2D lumen_sceneDepth0;
layout(r32f, binding = 1) writeonly uniform image2D lumen_sceneDepth1;
layout(r32f, binding = 2) writeonly uniform image2D lumen_sceneDepth2;
uniform sampler2D lumen_mainDepth0;
uniform sampler2D lumen_mainDepth1;
uniform sampler2D lumen_mainDepth2;
uniform sampler2D lumen_geometryDepth;
uniform sampler2D lumen_geometryOpaqueDepth;
uniform vec4 lumen_sceneDepthPlanes;
uniform ivec2 lumen_size;

float linearDepth(float depth, float near, float far) {
    float ndc = depth * 2.0 - 1.0;
    return 2.0 * near * far / (far + near - ndc * (far - near));
}

float sceneDepth(float main, float geometry) {
    float near = lumen_sceneDepthPlanes.x;
    float far = max(lumen_sceneDepthPlanes.y, lumen_sceneDepthPlanes.w);
    float distance = far;
    if (main < 1.0) {
        distance = linearDepth(main, near, lumen_sceneDepthPlanes.y);
    }
    if (geometry < 1.0) {
        distance = min(distance, linearDepth(geometry, lumen_sceneDepthPlanes.z, lumen_sceneDepthPlanes.w));
    }
    if (main >= 1.0 && geometry >= 1.0) {
        return 1.0;
    }
    return 0.5 * ((far + near) / (far - near) - 2.0 * far * near / ((far - near) * distance)) + 0.5;
}

void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(texel, lumen_size))) {
        return;
    }
    float geometry = texelFetch(lumen_geometryDepth, texel, 0).r;
    float opaqueGeometry = texelFetch(lumen_geometryOpaqueDepth, texel, 0).r;
    imageStore(lumen_sceneDepth0, texel, vec4(sceneDepth(texelFetch(lumen_mainDepth0, texel, 0).r, geometry)));
    imageStore(lumen_sceneDepth1, texel, vec4(sceneDepth(texelFetch(lumen_mainDepth1, texel, 0).r, opaqueGeometry)));
    imageStore(lumen_sceneDepth2, texel, vec4(sceneDepth(texelFetch(lumen_mainDepth2, texel, 0).r, geometry)));
}

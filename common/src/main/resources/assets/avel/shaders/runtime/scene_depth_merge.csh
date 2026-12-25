#version 430

layout(local_size_x = 8, local_size_y = 8) in;
layout(r32f, binding = 0) writeonly uniform image2D avel_sceneDepth0;
layout(r32f, binding = 1) writeonly uniform image2D avel_sceneDepth1;
layout(r32f, binding = 2) writeonly uniform image2D avel_sceneDepth2;
uniform sampler2D avel_mainDepth0;
uniform sampler2D avel_mainDepth1;
uniform sampler2D avel_mainDepth2;
uniform sampler2D avel_geometryDepth;
uniform sampler2D avel_geometryOpaqueDepth;
uniform vec4 avel_sceneDepthPlanes;
uniform ivec2 avel_size;
uniform int avel_writesWithoutHand;
// 0 on frames no geometry source drew: the copies then hold the scene depths unchanged.
uniform int avel_hasGeometry;

float linearDepth(float depth, float near, float far) {
    float ndc = depth * 2.0 - 1.0;
    return 2.0 * near * far / (far + near - ndc * (far - near));
}

float sceneDepth(float main, float geometry) {
    float near = avel_sceneDepthPlanes.x;
    float far = max(avel_sceneDepthPlanes.y, avel_sceneDepthPlanes.w);
    float distance = far;
    if (main < 1.0) {
        distance = linearDepth(main, near, avel_sceneDepthPlanes.y);
    }
    if (geometry < 1.0) {
        distance = min(distance, linearDepth(geometry, avel_sceneDepthPlanes.z, avel_sceneDepthPlanes.w));
    }
    if (main >= 1.0 && geometry >= 1.0) {
        return 1.0;
    }
    return 0.5 * ((far + near) / (far - near) - 2.0 * far * near / ((far - near) * distance)) + 0.5;
}

void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    if (any(greaterThanEqual(texel, avel_size))) {
        return;
    }
    if (avel_hasGeometry == 0) {
        imageStore(avel_sceneDepth0, texel, vec4(texelFetch(avel_mainDepth0, texel, 0).r));
        imageStore(avel_sceneDepth1, texel, vec4(texelFetch(avel_mainDepth1, texel, 0).r));
        if (avel_writesWithoutHand != 0) {
            imageStore(avel_sceneDepth2, texel, vec4(texelFetch(avel_mainDepth2, texel, 0).r));
        }
        return;
    }
    float geometry = texelFetch(avel_geometryDepth, texel, 0).r;
    float opaqueGeometry = texelFetch(avel_geometryOpaqueDepth, texel, 0).r;
    imageStore(avel_sceneDepth0, texel, vec4(sceneDepth(texelFetch(avel_mainDepth0, texel, 0).r, geometry)));
    imageStore(avel_sceneDepth1, texel, vec4(sceneDepth(texelFetch(avel_mainDepth1, texel, 0).r, opaqueGeometry)));
    if (avel_writesWithoutHand != 0) {
        imageStore(avel_sceneDepth2, texel, vec4(sceneDepth(texelFetch(avel_mainDepth2, texel, 0).r, geometry)));
    }
}

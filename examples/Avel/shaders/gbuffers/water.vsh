#version 450 core

#include "/lib/common.glsl"

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out float vertexAlpha;
out vec3 viewPosition;
out vec3 viewNormal;
flat out int isWater;
out float lodWater;

void main() {
    isWater = avel_vertex_entity().x == 10001 ? 1 : 0;
    lodWater = float(avel_vertex_mid_tex() == vec2(0.0));
    vec4 modelPosition = avel_vertex_position();
    // DH water tops sit at y + 1, vanilla source water at y + 8/9; without this the step shows as a dark seam.
    if (isWater == 1 && lodWater > 0.5 && avel_vertex_normal().y > 0.5) {
        modelPosition.y -= 1.0 / 9.0;
    }
    gl_Position = projectionMatrix * modelViewMatrix * modelPosition;
    texcoord = (textureMatrix * vec4(avel_vertex_uv0(), 0.0, 1.0)).xy;
    lightmapCoord = avel_vertex_uv2();
    tint = vec4(avel_vertex_color().rgb, 1.0);
    vertexAlpha = avel_vertex_color().a;
    viewPosition = (modelViewMatrix * modelPosition).xyz;
    viewNormal = normalize(mat3(normalMatrix) * avel_vertex_normal());
}

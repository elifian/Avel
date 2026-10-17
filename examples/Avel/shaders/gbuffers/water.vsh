#version 450 core

#include "/lib/common.glsl"

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out vec3 viewPosition;
out vec3 viewNormal;
flat out int isWater;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * avel_vertex_position();
    texcoord = (textureMatrix * vec4(avel_vertex_uv0(), 0.0, 1.0)).xy;
    lightmapCoord = avel_vertex_uv2();
    tint = vec4(avel_vertex_color().rgb, 1.0);
    viewPosition = (modelViewMatrix * avel_vertex_position()).xyz;
    viewNormal = normalize(mat3(normalMatrix) * avel_vertex_normal());
    isWater = avel_vertex_entity().x == 10001 ? 1 : 0;
}

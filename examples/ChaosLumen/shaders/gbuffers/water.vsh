#version 450 core

#include "/lib/common.glsl"

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out vec3 viewPosition;
out vec3 viewNormal;
flat out int isWater;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * lumen_vertex_position();
    texcoord = (textureMatrix * vec4(lumen_vertex_uv0(), 0.0, 1.0)).xy;
    lightmapCoord = lumen_vertex_uv2();
    tint = vec4(lumen_vertex_color().rgb, 1.0);
    viewPosition = (modelViewMatrix * lumen_vertex_position()).xyz;
    viewNormal = normalize(mat3(normalMatrix) * lumen_vertex_normal());
    isWater = lumen_vertex_entity().x == 10001 ? 1 : 0;
}

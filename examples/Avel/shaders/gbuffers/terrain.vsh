#version 450 core

#include "/lib/common.glsl"
#include "/lib/waving.glsl"
#include "/lib/shore.glsl"

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out float ao;
out vec3 viewPosition;
out vec3 viewNormal;
flat out int material;
out float lodLava;

void main() {
    texcoord = (textureMatrix * vec4(avel_vertex_uv0(), 0.0, 1.0)).xy;
    lightmapCoord = avel_vertex_uv2();
    tint = vec4(avel_vertex_color().rgb, 1.0);
    ao = avel_vertex_color().a;
    material = materialOf(avel_vertex_entity().x);
    lodLava = float(material == MATERIAL_LAVA && avel_vertex_mid_tex() == vec2(0.0));
    viewPosition = (modelViewMatrix * avel_vertex_position()).xyz;
#ifdef LAVA_EDGES
    markBlockVertex(avel_toWorld(viewPosition), avel_vertex_mid_block().xyz, avel_vertex_entity().x, avel_vertex_uv0(),
            avel_vertex_mid_tex());
#endif
#ifdef WAVING_PLANTS
    vec3 world = avel_toWorld(viewPosition);
    viewPosition += mat3(gbufferModelView) * waveOffset(world, material, texcoord.y < avel_vertex_mid_tex().y,
            lightmapCoord.y);
#endif
    gl_Position = projectionMatrix * vec4(viewPosition, 1.0);
    viewNormal = normalize(mat3(normalMatrix) * avel_vertex_normal());
}

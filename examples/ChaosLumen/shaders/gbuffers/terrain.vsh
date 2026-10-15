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
    texcoord = (textureMatrix * vec4(lumen_vertex_uv0(), 0.0, 1.0)).xy;
    lightmapCoord = lumen_vertex_uv2();
    tint = vec4(lumen_vertex_color().rgb, 1.0);
    ao = lumen_vertex_color().a;
    material = materialOf(lumen_vertex_entity().x);
    lodLava = float(material == MATERIAL_LAVA && lumen_vertex_mid_tex() == vec2(0.0));
    viewPosition = (modelViewMatrix * lumen_vertex_position()).xyz;
#ifdef LAVA_EDGES
    markBlockVertex(lumen_toWorld(viewPosition), lumen_vertex_mid_block().xyz, lumen_vertex_entity().x);
#endif
#ifdef WAVING_PLANTS
    vec3 world = lumen_toWorld(viewPosition);
    viewPosition += mat3(gbufferModelView) * waveOffset(world, material, texcoord.y < lumen_vertex_mid_tex().y,
            lightmapCoord.y);
#endif
    gl_Position = projectionMatrix * vec4(viewPosition, 1.0);
    viewNormal = normalize(mat3(normalMatrix) * lumen_vertex_normal());
}

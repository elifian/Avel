#version 450 core

#include "/lib/common.glsl"
#include "/avel/shadow.glsl"
#include "/lib/waving.glsl"
#include "/lib/shore.glsl"

uniform int renderStage;

out vec2 texcoord;
out vec4 tint;
flat out int faint;

void main() {
    texcoord = (textureMatrix * vec4(avel_vertex_uv0(), 0.0, 1.0)).xy;
    tint = avel_vertex_color();
    int id = avel_vertex_entity().x;
#ifdef GRASS_SHADOWS
    faint = 0;
#else
    faint = id == 10002 ? 1 : 0;
#endif
    if (renderStage == MC_RENDER_STAGE_TERRAIN_TRANSLUCENT && id != 10001) {
        gl_Position = vec4(-10.0, -10.0, -10.0, 1.0);
        return;
    }
    vec3 shadowView = (modelViewMatrix * avel_vertex_position()).xyz;
    bool isTop = texcoord.y < avel_vertex_mid_tex().y;
    if (id == 10002 && isTop) {
        shadowView += mat3(modelViewMatrix) * avel_vertex_normal() * 0.35;
    }
#ifdef LAVA_EDGES
    vec3 shadowWorld = (shadowModelViewInverse * vec4(shadowView, 1.0)).xyz + cameraPosition;
    markBlockVertex(shadowWorld, avel_vertex_mid_block().xyz, id, avel_vertex_uv0(), avel_vertex_mid_tex());
#endif
#ifdef WAVING_PLANTS
    vec3 world = (shadowModelViewInverse * vec4(shadowView, 1.0)).xyz + cameraPosition;
    float skyLight = avel_vertex_uv2().y;
    shadowView += mat3(shadowModelView) * waveOffset(world, materialOf(id), isTop, skyLight);
#endif
    gl_Position = projectionMatrix * vec4(shadowView, 1.0);
    gl_Position.xyz = avel_distortShadow(gl_Position.xyz, SHADOW_DISTORTION);
}

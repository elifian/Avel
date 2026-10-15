#version 450 core

#include "/lib/common.glsl"
#include "/lumen/shadow.glsl"
#include "/lib/waving.glsl"
#include "/lib/shore.glsl"

out vec2 texcoord;
out vec4 tint;
flat out int faint;

void main() {
    texcoord = (textureMatrix * vec4(lumen_vertex_uv0(), 0.0, 1.0)).xy;
    tint = lumen_vertex_color();
    int id = lumen_vertex_entity().x;
#ifdef GRASS_SHADOWS
    faint = 0;
#else
    faint = id == 10002 ? 1 : 0;
#endif
    if (id == 10001) {
        gl_Position = vec4(-10.0, -10.0, -10.0, 1.0);
        return;
    }
    vec3 shadowView = (modelViewMatrix * lumen_vertex_position()).xyz;
    bool isTop = texcoord.y < lumen_vertex_mid_tex().y;
    if (id == 10002 && isTop) {
        shadowView += mat3(modelViewMatrix) * lumen_vertex_normal() * 0.35;
    }
#ifdef LAVA_EDGES
    vec3 shadowWorld = (shadowModelViewInverse * vec4(shadowView, 1.0)).xyz + cameraPosition;
    markBlockVertex(shadowWorld, lumen_vertex_mid_block().xyz, id);
#endif
#ifdef WAVING_PLANTS
    vec3 world = (shadowModelViewInverse * vec4(shadowView, 1.0)).xyz + cameraPosition;
    float skyLight = lumen_vertex_uv2().y;
    shadowView += mat3(shadowModelView) * waveOffset(world, materialOf(id), isTop, skyLight);
#endif
    gl_Position = projectionMatrix * vec4(shadowView, 1.0);
    gl_Position.xyz = lumen_distortShadow(gl_Position.xyz, SHADOW_DISTORTION);
}

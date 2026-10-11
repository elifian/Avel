#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/common.glsl"
#include "/lumen/shadow.glsl"
#include "/lib/waving.glsl"

in vec4 mc_Entity;
in vec2 mc_midTexCoord;

out vec2 texcoord;
out vec4 tint;
flat out int faint;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    tint = gl_Color;
    int id = int(mc_Entity.x + 0.5);
#ifdef GRASS_SHADOWS
    faint = 0;
#else
    faint = id == 10002 ? 1 : 0;
#endif
    if (id == 10001) {
        gl_Position = vec4(-10.0, -10.0, -10.0, 1.0);
        return;
    }
    vec3 shadowView = (gl_ModelViewMatrix * gl_Vertex).xyz;
#ifdef WAVING_PLANTS
    vec3 world = (shadowModelViewInverse * vec4(shadowView, 1.0)).xyz + cameraPosition;
    float skyLight = (gl_TextureMatrix[1] * gl_MultiTexCoord1).y;
    shadowView += mat3(shadowModelView) * waveOffset(world, materialOf(mc_Entity.x), texcoord.y < mc_midTexCoord.y, skyLight);
#endif
    gl_Position = gl_ProjectionMatrix * vec4(shadowView, 1.0);
    gl_Position.xyz = lumen_distortShadow(gl_Position.xyz, SHADOW_DISTORTION);
}

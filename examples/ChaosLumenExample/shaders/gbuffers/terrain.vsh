#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/common.glsl"
#include "/lib/waving.glsl"

in vec4 mc_Entity;
in vec2 mc_midTexCoord;

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out float ao;
out vec3 viewPosition;
out vec3 viewNormal;
flat out int material;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = vec4(gl_Color.rgb, 1.0);
    ao = gl_Color.a;
    material = materialOf(mc_Entity.x);
    viewPosition = (gl_ModelViewMatrix * gl_Vertex).xyz;
#ifdef WAVING_PLANTS
    vec3 world = lumen_toWorld(viewPosition);
    viewPosition += mat3(gbufferModelView) * waveOffset(world, material, texcoord.y < mc_midTexCoord.y, lightmapCoord.y);
#endif
    gl_Position = gl_ProjectionMatrix * vec4(viewPosition, 1.0);
    viewNormal = normalize(gl_NormalMatrix * gl_Normal);
}

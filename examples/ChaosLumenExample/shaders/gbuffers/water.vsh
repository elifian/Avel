#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/common.glsl"

in vec4 mc_Entity;

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out vec3 viewPosition;
out vec3 viewNormal;
flat out int isWater;

void main() {
    gl_Position = ftransform();
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = vec4(gl_Color.rgb, 1.0);
    viewPosition = (gl_ModelViewMatrix * gl_Vertex).xyz;
    viewNormal = normalize(gl_NormalMatrix * gl_Normal);
    isWater = int(mc_Entity.x + 0.5) == 10001 ? 1 : 0;
}

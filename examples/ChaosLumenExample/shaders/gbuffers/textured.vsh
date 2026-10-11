#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/common.glsl"

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;
out vec3 viewPosition;
out vec3 viewNormal;

void main() {
    gl_Position = ftransform();
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = gl_Color;
    viewPosition = (gl_ModelViewMatrix * gl_Vertex).xyz;
    viewNormal = normalize(gl_NormalMatrix * gl_Normal);
}

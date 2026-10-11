#version 330 compatibility

#include "/lib/common.glsl"

out vec4 tint;

const float LINE_WIDTH = 2.0;
const mat4 VIEW_SCALE = mat4(mat3(1.0 - 1.0 / 256.0));

void main() {
    vec4 start = gl_ProjectionMatrix * VIEW_SCALE * gl_ModelViewMatrix * gl_Vertex;
    vec4 end = gl_ProjectionMatrix * VIEW_SCALE * gl_ModelViewMatrix * vec4(gl_Vertex.xyz + gl_Normal, 1.0);
    vec3 startNdc = start.xyz / start.w;
    vec3 endNdc = end.xyz / end.w;
    vec2 screenSize = vec2(viewWidth, viewHeight);
    vec2 direction = normalize((endNdc.xy - startNdc.xy) * screenSize);
    vec2 offset = vec2(-direction.y, direction.x) * LINE_WIDTH / screenSize;
    if (offset.x < 0.0) {
        offset = -offset;
    }
    if (gl_VertexID % 2 != 0) {
        offset = -offset;
    }
    gl_Position = vec4((startNdc + vec3(offset, 0.0)) * start.w, start.w);
    tint = gl_Color;
}

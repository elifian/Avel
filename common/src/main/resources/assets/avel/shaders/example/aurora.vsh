#version 150

uniform mat4 screenToRayDirection;

const vec2 SCREEN_COVERING_TRIANGLE[3] = vec2[3](vec2(-1.0, -1.0), vec2(3.0, -1.0), vec2(-1.0, 3.0));

out vec3 worldRayDirection;

void main() {
    vec2 screenPosition = SCREEN_COVERING_TRIANGLE[gl_VertexID];
    worldRayDirection = (screenToRayDirection * vec4(screenPosition, 1.0, 0.0)).xyz;
    gl_Position = vec4(screenPosition, 0.0, 1.0);
}

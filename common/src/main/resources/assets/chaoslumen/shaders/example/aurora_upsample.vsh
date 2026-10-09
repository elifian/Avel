#version 150

const vec2 SCREEN_COVERING_TRIANGLE[3] = vec2[3](vec2(-1.0, -1.0), vec2(3.0, -1.0), vec2(-1.0, 3.0));

out vec2 textureCoordinate;

void main() {
    vec2 screenPosition = SCREEN_COVERING_TRIANGLE[gl_VertexID];
    textureCoordinate = screenPosition * 0.5 + 0.5;
    gl_Position = vec4(screenPosition, 0.0, 1.0);
}

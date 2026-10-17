#version 450 core

layout(location = 0) out vec2 texcoord;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * avel_vertex_position();
    texcoord = avel_vertex_uv0();
}

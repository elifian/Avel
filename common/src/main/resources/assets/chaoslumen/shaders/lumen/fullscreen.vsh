#version 450 core

layout(location = 0) out vec2 texcoord;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * lumen_vertex_position();
    texcoord = lumen_vertex_uv0();
}

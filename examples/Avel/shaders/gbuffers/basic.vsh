#version 450 core

out vec4 tint;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * avel_vertex_position();
    tint = avel_vertex_color();
}

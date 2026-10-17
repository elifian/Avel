#version 450 core

out vec4 tint;
out vec3 viewPosition;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * avel_vertex_position();
    tint = avel_vertex_color();
    viewPosition = (modelViewMatrix * avel_vertex_position()).xyz;
}

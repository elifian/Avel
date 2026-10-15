#version 450 core

out vec4 tint;
out vec3 viewPosition;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * lumen_vertex_position();
    tint = lumen_vertex_color();
    viewPosition = (modelViewMatrix * lumen_vertex_position()).xyz;
}

#version 450 core

out vec2 texcoord;
out vec2 lightmapCoord;
out vec4 tint;

void main() {
    gl_Position = projectionMatrix * modelViewMatrix * avel_vertex_position();
    texcoord = (textureMatrix * vec4(avel_vertex_uv0(), 0.0, 1.0)).xy;
    lightmapCoord = avel_vertex_uv2();
    tint = avel_vertex_color();
}

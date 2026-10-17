#version 430

layout(local_size_x = 1) in;
layout(std430, binding = 0) writeonly buffer AvelCenterDepth {
    float avel_centerDepth;
};
uniform sampler2D avel_depth;

void main() {
    avel_centerDepth = texelFetch(avel_depth, textureSize(avel_depth, 0) / 2, 0).r;
}

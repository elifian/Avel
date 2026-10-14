#version 430

layout(local_size_x = 1) in;
layout(std430, binding = 0) writeonly buffer LumenCenterDepth {
    float lumen_centerDepth;
};
uniform sampler2D lumen_depth;

void main() {
    lumen_centerDepth = texelFetch(lumen_depth, textureSize(lumen_depth, 0) / 2, 0).r;
}

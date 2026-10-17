#version 450 core

#define CLOUD_MAP_WRITER
#include "/lib/clouds.glsl"

layout(local_size_x = 8, local_size_y = 8, local_size_z = 1) in;

void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    ivec2 firstCell = ivec2(floor(cloudOrigin().xz / CLOUD_CELL)) - CLOUD_MAP_SIZE / 2;
    ivec2 cell = firstCell + (((texel - firstCell) % CLOUD_MAP_SIZE) + CLOUD_MAP_SIZE) % CLOUD_MAP_SIZE;
    imageStore(cloudMap, texel, vec4(cloudShape(vec2(cell), auroraAmount()) ? 1.0 : 0.0));
}

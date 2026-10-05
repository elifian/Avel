#version 430 core

layout(local_size_x = 8, local_size_y = 8, local_size_z = 1) in;
layout(binding = 0, IMAGE_FORMAT) uniform writeonly IMAGE_TYPE clearedImage;

void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
#ifdef IMAGE_IS_3D
    ivec3 size = imageSize(clearedImage);
    if (texel.x < size.x && texel.y < size.y) {
        for (int layer = 0; layer < size.z; layer++) {
            imageStore(clearedImage, ivec3(texel, layer), ZERO_VALUE);
        }
    }
#else
    ivec2 size = imageSize(clearedImage);
    if (texel.x < size.x && texel.y < size.y) {
        imageStore(clearedImage, texel, ZERO_VALUE);
    }
#endif
}

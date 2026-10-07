#version 430

layout(local_size_x = 8, local_size_y = 8) in;
layout(r32ui, binding = 0) uniform uimage2D lumen_reconstructed;
uniform sampler2D lumen_motion;
uniform vec2 lumen_inputSize;

void main() {
    ivec2 texel = ivec2(gl_GlobalInvocationID.xy);
    ivec2 size = ivec2(lumen_inputSize);
    if (any(greaterThanEqual(texel, size))) {
        return;
    }
    vec4 motion = texelFetch(lumen_motion, texel, 0);
    if (motion.w <= 0.0) {
        return;
    }
    vec2 previous = ((vec2(texel) + 0.5) / lumen_inputSize + motion.xy) * lumen_inputSize - 0.5;
    ivec2 base = ivec2(floor(previous));
    uint value = floatBitsToUint(motion.w);
    for (int y = 0; y <= 1; y++) {
        for (int x = 0; x <= 1; x++) {
            ivec2 target = base + ivec2(x, y);
            if (all(greaterThanEqual(target, ivec2(0))) && all(lessThan(target, size))) {
                imageAtomicMin(lumen_reconstructed, target, value);
            }
        }
    }
}

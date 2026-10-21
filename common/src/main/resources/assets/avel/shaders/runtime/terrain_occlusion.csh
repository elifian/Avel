#version 430

layout(local_size_x = 64) in;

layout(std430, binding = 0) readonly buffer AvelSections {
    ivec4 avel_sections[];
};
layout(std430, binding = 1) buffer AvelFirstCommands {
    uint avel_firstCommands[];
};
layout(std430, binding = 2) buffer AvelSecondCommands {
    uint avel_secondCommands[];
};

uniform int avel_commandCount;
uniform int avel_secondPhase;
uniform ivec3 avel_cameraBlock;
uniform vec3 avel_cameraFraction;

const uint COMMAND_INTS = 5u;
const uint INSTANCE_COUNT = 1u;
const uint BASE_INSTANCE = 4u;
const float SECTION_HALF_SIZE = 8.0;
const float SECTION_RADIUS = 9.0;

AVEL_HIZ_OCCLUSION

bool avel_isOccluded(uint command) {
    ivec3 origin = avel_sections[avel_firstCommands[command + BASE_INSTANCE]].xyz;
    vec3 centre = vec3(origin - avel_cameraBlock) - avel_cameraFraction + SECTION_HALF_SIZE;
    return chaosHiZOccluded(centre, SECTION_RADIUS);
}

void main() {
    uint draw = gl_GlobalInvocationID.x;
    if (draw >= uint(avel_commandCount)) {
        return;
    }
    uint command = draw * COMMAND_INTS;
    if (avel_secondPhase != 0) {
        if (avel_secondCommands[command + INSTANCE_COUNT] != 0u && avel_isOccluded(command)) {
            avel_secondCommands[command + INSTANCE_COUNT] = 0u;
        }
        return;
    }
    bool occluded = avel_isOccluded(command);
    for (uint word = 0u; word < COMMAND_INTS; word++) {
        avel_secondCommands[command + word] = avel_firstCommands[command + word];
    }
    avel_secondCommands[command + INSTANCE_COUNT] = occluded ? 1u : 0u;
    avel_firstCommands[command + INSTANCE_COUNT] = occluded ? 0u : 1u;
}

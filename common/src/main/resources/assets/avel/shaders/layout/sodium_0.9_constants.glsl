#define AVEL_SODIUM_REGIONS_PER_DRAW 256
uniform vec4 avel_sodium_regionOffsets[AVEL_SODIUM_REGIONS_PER_DRAW];
#define avel_sodium_regionOffset (avel_sodium_regionOffsets[gl_BaseInstanceARB].xyz)
uniform vec2 avel_sodium_texCoordShrink;
const uint AVEL_SODIUM_POSITION_BITS = 20u;
const uint AVEL_SODIUM_POSITION_MAX_COORD = 1u << AVEL_SODIUM_POSITION_BITS;
const uint AVEL_SODIUM_TEXTURE_BITS = 15u;
const uint AVEL_SODIUM_TEXTURE_MAX_COORD = 1u << AVEL_SODIUM_TEXTURE_BITS;
const uint AVEL_SODIUM_TEXTURE_MAX_VALUE = AVEL_SODIUM_TEXTURE_MAX_COORD - 1u;
const float AVEL_SODIUM_VERTEX_SCALE = 32.0 / float(AVEL_SODIUM_POSITION_MAX_COORD);
const float AVEL_SODIUM_VERTEX_OFFSET = -8.0;

vec3 avel_position;
vec4 avel_color;
vec2 avel_uv0;
vec2 avel_uv1;
vec2 avel_uv2;
vec3 avel_normal;
ivec2 avel_entity;
vec2 avel_midTexCoord;
vec4 avel_tangent;
vec4 avel_midBlock;
vec3 avel_velocity;
int avel_emissionPaletteIndex;
float avel_staticBlockLightmap;
vec4 avel_dynamicLightColor;
const int AVEL_MID_BLOCK_BYTE_MASK = 255;
const int AVEL_MID_BLOCK_LIGHT_MASK = 15;
const int AVEL_MID_BLOCK_EMISSION_SHIFT = 4;
void avel_unpackMidBlock(vec4 packedMidBlock) {
    int lightAndEmission = int(packedMidBlock.w) & AVEL_MID_BLOCK_BYTE_MASK;
    avel_midBlock = vec4(packedMidBlock.xyz, float(lightAndEmission & AVEL_MID_BLOCK_LIGHT_MASK));
    avel_emissionPaletteIndex = lightAndEmission >> AVEL_MID_BLOCK_EMISSION_SHIFT;
}
vec4 avel_vertex_position() { return vec4(avel_position, 1.0); }
vec4 avel_vertex_color() { return avel_color; }
vec2 avel_vertex_uv0() { return avel_uv0; }
vec2 avel_vertex_uv1() { return avel_uv1; }
vec2 avel_vertex_uv2() { return avel_uv2; }
vec3 avel_vertex_normal() { return avel_normal; }
ivec2 avel_vertex_entity() { return avel_entity; }
vec2 avel_vertex_mid_tex() { return avel_midTexCoord; }
vec4 avel_vertex_tangent() { return avel_tangent; }
vec4 avel_vertex_mid_block() { return avel_midBlock; }
vec3 avel_vertex_velocity() { return avel_velocity; }

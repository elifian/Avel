vec3 lumen_position;
vec4 lumen_color;
vec2 lumen_uv0;
vec2 lumen_uv1;
vec2 lumen_uv2;
vec3 lumen_normal;
ivec2 lumen_entity;
vec2 lumen_midTexCoord;
vec4 lumen_tangent;
vec4 lumen_midBlock;
vec3 lumen_velocity;
int lumen_emissionPaletteIndex;
float lumen_staticBlockLightmap;
vec4 lumen_dynamicLightColor;
const int LUMEN_MID_BLOCK_BYTE_MASK = 255;
const int LUMEN_MID_BLOCK_LIGHT_MASK = 15;
const int LUMEN_MID_BLOCK_EMISSION_SHIFT = 4;
void lumen_unpackMidBlock(vec4 packedMidBlock) {
    int lightAndEmission = int(packedMidBlock.w) & LUMEN_MID_BLOCK_BYTE_MASK;
    lumen_midBlock = vec4(packedMidBlock.xyz, float(lightAndEmission & LUMEN_MID_BLOCK_LIGHT_MASK));
    lumen_emissionPaletteIndex = lightAndEmission >> LUMEN_MID_BLOCK_EMISSION_SHIFT;
}
vec4 lumen_vertex_position() { return vec4(lumen_position, 1.0); }
vec4 lumen_vertex_color() { return lumen_color; }
vec2 lumen_vertex_uv0() { return lumen_uv0; }
vec2 lumen_vertex_uv1() { return lumen_uv1; }
vec2 lumen_vertex_uv2() { return lumen_uv2; }
vec3 lumen_vertex_normal() { return lumen_normal; }
ivec2 lumen_vertex_entity() { return lumen_entity; }
vec2 lumen_vertex_mid_tex() { return lumen_midTexCoord; }
vec4 lumen_vertex_tangent() { return lumen_tangent; }
vec4 lumen_vertex_mid_block() { return lumen_midBlock; }
vec3 lumen_vertex_velocity() { return lumen_velocity; }

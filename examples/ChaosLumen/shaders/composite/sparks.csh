#version 450 core

#include "/lib/sparks.glsl"

layout(local_size_x = 8, local_size_y = 8, local_size_z = 1) in;

uniform sampler2D depthtex0;

const float SPARK_TILE = 8.0;
const float SPARK_RANGE = 48.0;
const float SPARK_CHANCE = 0.06;

void main() {
    uint slot = uint(frameCounter & 1);
    if (gl_GlobalInvocationID.xy == uvec2(0u)) {
        sparkCount[1u - slot] = 0u;
    }
    vec2 screen = vec2(viewWidth, viewHeight);
    vec2 tile = vec2(gl_GlobalInvocationID.xy);
    vec2 uv = (tile + 0.5) * SPARK_TILE / screen;
    if (uv.x > 1.0 || uv.y > 1.0) {
        return;
    }
    if (lumen_decodeMaterial(texelFetch(surfaceTex, ivec2(uv * screen), 0)) != MATERIAL_LAVA
            || lumen_decodeNormal(texture(normalTex, uv)).y < 0.5) {
        return;
    }
    vec3 view = lumen_toView(uv, texture(depthtex0, uv).r);
    if (length(view) > SPARK_RANGE) {
        return;
    }
    vec3 world = lumen_toWorld(view);
    vec2 cell = floor(world.xz);
    float seed = lumen_hash12(cell + floor(world.y) * 7.13);
    float time = frameTimeCounter / SPARK_CYCLE + seed;
    if (lumen_hash12(cell + floor(time) * vec2(5.3, 2.9)) > SPARK_CHANCE) {
        return;
    }
    vec3 base = vec3(cell.x + 0.5, world.y, cell.y + 0.5);
    vec3 baseView = (gbufferModelView * vec4(base - cameraPosition, 1.0)).xyz;
    if (baseView.z >= 0.0 || floor(lumen_toScreen(baseView).xy * screen / SPARK_TILE) != tile) {
        return;
    }
    uint index = atomicAdd(sparkCount[slot], 1u);
    if (index < uint(SPARK_LIMIT)) {
        sparks[index] = vec4(base, seed);
    }
}

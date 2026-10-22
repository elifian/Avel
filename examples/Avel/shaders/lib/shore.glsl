#ifndef LIB_SHORE
#define LIB_SHORE

#include "/lib/common.glsl"

const ivec3 SHORE_GRID = ivec3(64, 64, 64);
const uint SHORE_MEMORY_FRAMES = 30u;
const uint SHORE_REFRESH_FRAMES = 8u;

buffer lavaShore {
    uvec2 shoreBlocks[SHORE_GRID.x * SHORE_GRID.y * SHORE_GRID.z];
};

bool shoreInRange(ivec3 block) {
    ivec3 offset = block - ivec3(floor(cameraPosition));
    return all(greaterThanEqual(offset, -SHORE_GRID / 2)) && all(lessThan(offset, SHORE_GRID / 2));
}

uint shoreKey(ivec3 block) {
    uvec3 wrapped = uvec3(block) & 1023u;
    return wrapped.x | wrapped.y << 10 | wrapped.z << 20;
}

int shoreIndex(ivec3 block) {
    ivec3 cell = block & (SHORE_GRID - 1);
    return (cell.y * SHORE_GRID.z + cell.z) * SHORE_GRID.x + cell.x;
}

void markSolidBlock(ivec3 block) {
    if (shoreInRange(block)) {
        int index = shoreIndex(block);
        uint key = shoreKey(block);
        uint stamp = uint(frameCounter) + 1u;
        uvec2 cell = shoreBlocks[index];
        if (cell.y != key || stamp - cell.x >= SHORE_REFRESH_FRAMES) {
            shoreBlocks[index] = uvec2(stamp, key);
        }
    }
}

void markBlockVertex(vec3 world, vec3 midBlock, int blockId, vec2 uv, vec2 midTex) {
    vec3 toCenter = midBlock / 64.0;
    bool isQuadCorner = all(lessThan(uv, midTex));
    if (isQuadCorner && dot(toCenter, toCenter) > 0.0 && blockId != 10002 && blockId != 10004) {
        markSolidBlock(ivec3(floor(world + toCenter)));
    }
}

bool isSolidBlock(ivec3 block) {
    if (!shoreInRange(block)) {
        return false;
    }
    uvec2 cell = shoreBlocks[shoreIndex(block)];
    return cell.x != 0u && cell.y == shoreKey(block) && uint(frameCounter) + 1u - cell.x < SHORE_MEMORY_FRAMES;
}

#endif

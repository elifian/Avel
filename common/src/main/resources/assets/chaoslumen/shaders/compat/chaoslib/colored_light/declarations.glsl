const float CHAOSLIB_SKY_ONLY_LIGHTMAP_U = 0.03125;
const float CHAOSLIB_FACE_SAMPLE_DISTANCE = 0.501;
const float CHAOSLIB_MIN_TOTAL_LIGHT = 0.02;
const float CHAOSLIB_MAX_LIGHT_SCALE = 6.0;
const float CHAOSLIB_SURFACE_TINT = 1.0;
const float CHAOSLIB_SATURATION = 1.5;
const float CHAOSLIB_DISPLAY_GAMMA = 2.2;
const float CHAOSLIB_LIGHTMAP_LEVELS = 16.0;
const float CHAOSLIB_LIGHTMAP_TEXEL_CENTER = 0.5;
const int CHAOSLIB_SECTION_SHIFT = 4;
const int CHAOSLIB_VOXEL_IN_SECTION_MASK = 15;
const int CHAOSLIB_VOXELS_PER_SECTION_SHIFT = 12;
const ivec3 CHAOSLIB_VOXEL_STRIDE = ivec3(1, 256, 16);
const int CHAOSLIB_OUTSIDE_VOLUME = -(1 << 28);

float chaoslib_lightmapLevel(float lightmapCoordinate) {
    return lightmapCoordinate * CHAOSLIB_LIGHTMAP_LEVELS - CHAOSLIB_LIGHTMAP_TEXEL_CENTER;
}

float chaoslib_lightmapCoordinate(float lightLevel) {
    return (lightLevel + CHAOSLIB_LIGHTMAP_TEXEL_CENTER) / CHAOSLIB_LIGHTMAP_LEVELS;
}

vec3 chaoslib_lightmapAt(vec2 coordinate) {
    vec3 level = clamp(vec3(chaoslib_lightmapLevel(coordinate.x), chaoslib_lightmapLevel(coordinate.y), 0.0)
            / (CHAOSLIB_LIGHTMAP_LEVELS - 1.0), 0.0, 1.0);
    vec3 brightness = chaos_lightLevelBrightness(level);
    return vec3(brightness.x + brightness.y * chaoslib_SkyBrightness);
}

float chaoslib_heldLightExcess(float heldLightLevel, float eyeDistance, float blockLevel) {
    return max(heldLightLevel - eyeDistance - blockLevel, 0.0);
}

vec3 chaoslib_handsHueOffset(float mainHandExcess, float offHandExcess) {
    float totalExcess = mainHandExcess + offHandExcess;
    if (totalExcess <= 0.0) {
        return vec3(0.0);
    }
    vec3 mainHandOffset = chaos_lightHue(chaoslib_HeldLightMainHand.rgb) - 1.0;
    vec3 offHandOffset = chaos_lightHue(chaoslib_HeldLightOffHand.rgb) - 1.0;
    return (mainHandExcess * mainHandOffset + offHandExcess * offHandOffset) / totalExcess;
}

ivec3 chaoslib_sectionStride(ivec3 sectionCount) {
    return ivec3(sectionCount.y, 1, sectionCount.y * sectionCount.x) << CHAOSLIB_VOXELS_PER_SECTION_SHIFT;
}

int chaoslib_axisIndex(int voxel, int volumeSize, int ring, int sectionCount, int sectionStride, int voxelStride) {
    if (voxel < 0 || voxel >= volumeSize) {
        return CHAOSLIB_OUTSIDE_VOLUME;
    }
    int ringVoxel = voxel + ring;
    int section = (ringVoxel >> CHAOSLIB_SECTION_SHIFT) % sectionCount;
    return section * sectionStride + (ringVoxel & CHAOSLIB_VOXEL_IN_SECTION_MASK) * voxelStride;
}

ivec3 chaoslib_axisIndices(ivec3 voxel) {
    ivec3 volumeSize = ivec3(chaoslib_ColorVolumeSize);
    ivec3 ring = ivec3(chaoslib_ColorVolumeRing);
    ivec3 sectionCount = volumeSize >> CHAOSLIB_SECTION_SHIFT;
    ivec3 sectionStride = chaoslib_sectionStride(sectionCount);
    return ivec3(
            chaoslib_axisIndex(voxel.x, volumeSize.x, ring.x, sectionCount.x, sectionStride.x, CHAOSLIB_VOXEL_STRIDE.x),
            chaoslib_axisIndex(voxel.y, volumeSize.y, ring.y, sectionCount.y, sectionStride.y, CHAOSLIB_VOXEL_STRIDE.y),
            chaoslib_axisIndex(voxel.z, volumeSize.z, ring.z, sectionCount.z, sectionStride.z, CHAOSLIB_VOXEL_STRIDE.z));
}

vec4 chaoslib_colorAt(int voxelIndex) {
    return voxelIndex < 0 ? vec4(0.0) : texelFetch(chaoslib_ColorVolume, voxelIndex);
}

vec4 chaoslib_bilinearColorAt(ivec2 lowIndices, ivec2 highIndices, int sliceIndex, vec2 weight) {
    vec4 bottom = mix(chaoslib_colorAt(lowIndices.x + lowIndices.y + sliceIndex),
            chaoslib_colorAt(highIndices.x + lowIndices.y + sliceIndex), weight.x);
    vec4 top = mix(chaoslib_colorAt(lowIndices.x + highIndices.y + sliceIndex),
            chaoslib_colorAt(highIndices.x + highIndices.y + sliceIndex), weight.x);
    return mix(bottom, top, weight.y);
}

vec4 chaoslib_trilinearColorAt(vec3 voxelPosition) {
    ivec3 corner = ivec3(floor(voxelPosition));
    ivec3 lowIndices = chaoslib_axisIndices(corner);
    ivec3 highIndices = chaoslib_axisIndices(corner + 1);
    vec3 weight = fract(voxelPosition);
    vec4 nearSlice = chaoslib_bilinearColorAt(lowIndices.xy, highIndices.xy, lowIndices.z, weight.xy);
    vec4 farSlice = chaoslib_bilinearColorAt(lowIndices.xy, highIndices.xy, highIndices.z, weight.xy);
    return mix(nearSlice, farSlice, weight.z);
}

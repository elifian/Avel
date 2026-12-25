const float CHAOSLIB_MIN_TOTAL_LIGHT = 0.02;
const float CHAOSLIB_SURFACE_TINT = 1.0;
const float CHAOSLIB_SATURATION = 1.5;
const float CHAOSLIB_DISPLAY_GAMMA = 2.2;
const float CHAOSLIB_LIGHTMAP_LEVELS = 16.0;
const float CHAOSLIB_LIGHTMAP_TEXEL_CENTER = 0.5;

float chaoslib_lightmapLevel(float lightmapCoordinate) {
    return lightmapCoordinate * CHAOSLIB_LIGHTMAP_LEVELS - CHAOSLIB_LIGHTMAP_TEXEL_CENTER;
}

float chaoslib_lightmapCoordinate(float lightLevel) {
    return (lightLevel + CHAOSLIB_LIGHTMAP_TEXEL_CENTER) / CHAOSLIB_LIGHTMAP_LEVELS;
}

vec2 chaoslib_lightBrightness(vec2 coordinate) {
    vec3 level = clamp(vec3(chaoslib_lightmapLevel(coordinate.x), chaoslib_lightmapLevel(coordinate.y), 0.0)
            / (CHAOSLIB_LIGHTMAP_LEVELS - 1.0), 0.0, 1.0);
    vec3 brightness = chaos_lightLevelBrightness(level);
    return vec2(brightness.x, brightness.y * chaoslib_SkyBrightness);
}

vec3 chaoslib_lightmapAt(vec2 coordinate) {
    vec2 brightness = chaoslib_lightBrightness(coordinate);
    return vec3(brightness.x + brightness.y);
}

// The pack lights the recoloured albedo with its own sun and sky, so the lamp hue only gets the block light's share.
float chaoslib_blockLightShare(vec2 coordinate) {
    vec2 brightness = chaoslib_lightBrightness(coordinate);
    return brightness.x / max(brightness.x + brightness.y, CHAOSLIB_MIN_TOTAL_LIGHT);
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

vec4 chaoslib_colorLevels(vec3 position, vec3 faceNormal) {
    ivec3 origin = ivec3(chaoslib_ColorVolumeOrigin);
    return chaos_sampleColorVolume(chaoslib_ColorVolume, origin, ivec3(chaoslib_ColorVolumeSize), origin,
            position + chaoslib_ColorVolumeCamera, faceNormal);
}

#define AVEL_DYNAMIC_LIGHT_CAP chaoslib_reachingBlockLight

float chaoslib_reachingBlockLight(vec3 playerPosition) {
    if (chaoslib_HasColorVoxels == 0) {
        return 0.0;
    }
    vec3 levels = chaoslib_colorLevels(playerPosition, vec3(0.0)).rgb;
    return max(levels.r, max(levels.g, levels.b)) * (CHAOSLIB_LIGHTMAP_LEVELS - 1.0);
}

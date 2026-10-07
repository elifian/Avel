#ifndef LUMEN_DYNAMIC_LIGHT_FUNCTIONS
#define LUMEN_DYNAMIC_LIGHT_FUNCTIONS

const float LUMEN_DYNAMIC_LIGHTMAP_LEVELS = 16.0;
const float LUMEN_DYNAMIC_LIGHTMAP_TEXEL_CENTER = 0.5;
const float LUMEN_DYNAMIC_LIGHT_MIN_WEIGHT = 1.0e-4;

vec3 lumen_dynamicLightPlayerPosition(vec3 position) {
    return (gbufferModelViewInverse * (modelViewMatrix * vec4(position, 1.0))).xyz;
}

float lumen_dynamicLightLevelOf(int index, vec3 playerPosition) {
    vec4 positionAndRadius = lumenDynamicLightPositions[index];
    float falloff = 1.0 - distance(playerPosition, positionAndRadius.xyz) / positionAndRadius.w;
    return lumenDynamicLightColors[index].w * clamp(falloff, 0.0, 1.0);
}

vec4 lumen_dynamicLight(vec3 playerPosition) {
    vec3 weightedColor = vec3(0.0);
    float totalLevel = 0.0;
    float strongestLevel = 0.0;
    for (int i = 0; i < lumenDynamicLightCount; i++) {
        float level = lumen_dynamicLightLevelOf(i, playerPosition);
        weightedColor += lumenDynamicLightColors[i].rgb * level;
        totalLevel += level;
        strongestLevel = max(strongestLevel, level);
    }
    if (totalLevel < LUMEN_DYNAMIC_LIGHT_MIN_WEIGHT) {
        return vec4(0.0);
    }
    return vec4(weightedColor / totalLevel, strongestLevel);
}

float lumen_dynamicLightmapCoordinate(float lightLevel) {
    return (lightLevel + LUMEN_DYNAMIC_LIGHTMAP_TEXEL_CENTER) / LUMEN_DYNAMIC_LIGHTMAP_LEVELS;
}

#endif

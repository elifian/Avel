#ifndef AVEL_DYNAMIC_LIGHT_FUNCTIONS
#define AVEL_DYNAMIC_LIGHT_FUNCTIONS

const float AVEL_DYNAMIC_LIGHTMAP_LEVELS = 16.0;
const float AVEL_DYNAMIC_LIGHTMAP_TEXEL_CENTER = 0.5;
const float AVEL_DYNAMIC_LIGHT_MIN_WEIGHT = 1.0e-4;
const float AVEL_DYNAMIC_LIGHT_NO_CONE = -1.5;
const float AVEL_DYNAMIC_LIGHT_MIN_DISTANCE = 1.0e-4;

vec3 avel_dynamicLightPlayerPosition(vec3 position) {
    return (gbufferModelViewInverse * (modelViewMatrix * vec4(position, 1.0))).xyz;
}

float avel_dynamicLightLevelOf(int index, vec3 playerPosition) {
    vec4 positionAndRadius = avelDynamicLightPositions[index];
    vec4 cone = avelDynamicLightCones[index];
    vec4 extents = avelDynamicLightExtents[index];
    vec3 offset = playerPosition - positionAndRadius.xyz;
    float falloff = 1.0 - length(max(abs(offset) - extents.xyz, 0.0)) / positionAndRadius.w;
    float spot = 1.0;
    if (cone.w > AVEL_DYNAMIC_LIGHT_NO_CONE) {
        vec3 direction = offset / max(length(offset), AVEL_DYNAMIC_LIGHT_MIN_DISTANCE);
        spot = smoothstep(cone.w, max(extents.w, cone.w + AVEL_DYNAMIC_LIGHT_MIN_DISTANCE), dot(direction, cone.xyz));
    }
    return avelDynamicLightColors[index].w * clamp(falloff, 0.0, 1.0) * spot;
}

vec4 avel_dynamicLight(vec3 playerPosition, float occludedCap) {
    vec3 weightedColor = vec3(0.0);
    float totalLevel = 0.0;
    float strongestLevel = 0.0;
    for (int i = 0; i < avelDynamicLightCount; i++) {
        float level = avel_dynamicLightLevelOf(i, playerPosition);
        if (i >= avelDynamicLightFirstOccluded) {
            level = min(level, occludedCap);
        }
        weightedColor += avelDynamicLightColors[i].rgb * level;
        totalLevel += level;
        strongestLevel = max(strongestLevel, level);
    }
    if (totalLevel < AVEL_DYNAMIC_LIGHT_MIN_WEIGHT) {
        return vec4(0.0);
    }
    return vec4(weightedColor / totalLevel, strongestLevel);
}

vec4 avel_dynamicLight(vec3 playerPosition) {
    return avel_dynamicLight(playerPosition, AVEL_DYNAMIC_LIGHTMAP_LEVELS);
}

float avel_dynamicLightmapCoordinate(float lightLevel) {
    return (lightLevel + AVEL_DYNAMIC_LIGHTMAP_TEXEL_CENTER) / AVEL_DYNAMIC_LIGHTMAP_LEVELS;
}

#endif

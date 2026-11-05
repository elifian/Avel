#ifndef AVEL_WATER
#define AVEL_WATER

#include "/avel/noise.glsl"

// Schlick's approximation for an air to water interface (n = 1.333): 2% straight down, total at grazing angles.
float avel_waterFresnel(float facing) {
    float grazing = 1.0 - facing;
    float grazing2 = grazing * grazing;
    return grazing2 * grazing2 * grazing * 0.98 + 0.02;
}

float avel_waterHeight(vec2 position, float time) {
    float height = sin(dot(position, vec2(0.9, 0.4)) * 1.1 + time * 1.6) * 0.5;
    height += sin(dot(position, vec2(-0.5, 0.8)) * 1.7 + time * 2.1) * 0.3;
    height += (avel_valueNoise(position * 1.5 + vec2(time * 0.6, time * 0.3)) - 0.5) * 0.6;
    height += (avel_valueNoise(position * 3.7 - vec2(time * 0.9, -time * 0.5)) - 0.5) * 0.25;
    return height;
}

vec3 avel_waterNormal(vec3 world, vec3 worldNormal, float time, float strength) {
    if (worldNormal.y < 0.5) {
        return worldNormal;
    }
    const float sampleStep = 0.08;
    float center = avel_waterHeight(world.xz, time);
    float dx = (avel_waterHeight(world.xz + vec2(sampleStep, 0.0), time) - center) / sampleStep;
    float dz = (avel_waterHeight(world.xz + vec2(0.0, sampleStep), time) - center) / sampleStep;
    return normalize(vec3(-dx * strength, 1.0, -dz * strength));
}

float avel_waterOpacity(float surfaceAlpha, float thickness, float facing, float baseAlpha) {
    float alpha = surfaceAlpha * (2.0 - surfaceAlpha) * mix(baseAlpha * 1.67, 1.0, 1.0 - exp(-max(thickness,
            0.0) * 0.075));
    float grazing = 1.0 - facing;
    grazing *= grazing;
    return mix(alpha, 1.0, grazing * grazing);
}

float avel_sunGlint(vec3 reflected, vec3 lightDir, float pathRotationDegrees) {
    float facing = dot(reflected, lightDir);
    if (facing <= 0.0) {
        return 0.0;
    }
    float tilt = radians(pathRotationDegrees);
    vec3 pathAxis = vec3(0.0, sin(tilt), cos(tilt));
    vec3 alongPath = normalize(cross(lightDir, pathAxis));
    vec2 offset = abs(vec2(dot(reflected, alongPath), dot(reflected, pathAxis))) / facing;
    float square = max(offset.x, offset.y);
    return 1.0 - smoothstep(0.075, 0.09, square);
}

#endif

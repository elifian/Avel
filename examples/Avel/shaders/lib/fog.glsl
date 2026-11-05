#ifndef LIB_FOG
#define LIB_FOG

#include "/lib/sky.glsl"

float heightFogDepth(vec3 rayDirection, float rayLength, float scaleHeight) {
    float start = max(cameraPosition.y - 63.0, -32.0);
    float slope = rayDirection.y * rayLength / scaleHeight;
    float integral = abs(slope) < 1e-3 ? 1.0 : (1.0 - exp(-slope)) / slope;
    return exp(-start / scaleHeight) * rayLength * integral;
}

vec3 atmosphereFog(vec3 scene, vec3 viewDir, float distance, float fogEnd) {
    vec3 worldDir = normalize(mat3(gbufferModelViewInverse) * viewDir);
    float density = FOG_DENSITY * (1.0 + rainStrength * 2.5);
    float scaleHeight = 48.0 * FOG_ALTITUDE;
#ifdef BIOME_ATMOSPHERE
    density *= 1.0 + biomeDry * 0.3 + biomeHumid * 0.35 + biomeCold * 0.5;
    scaleHeight = mix(48.0, 22.0, biomeHumid) * FOG_ALTITUDE;
#endif
    density *= mix(1.0, 1.3, avel_sunsetAmount()) * mix(1.6, 1.0, avel_daylight());
    float cave = avel_caveFactor();
    float opticalDepth = heightFogDepth(worldDir, distance, scaleHeight) * 0.0011 * density;
    opticalDepth += distance * 0.00012 * density;
    float transmittance = exp(-opticalDepth * (1.0 - cave * 0.8));
    vec3 inscatter = skyRadiance(viewDir) * 0.75;
#ifdef CAVE_FOG
    inscatter = mix(inscatter, vec3(0.004, 0.005, 0.007), cave);
#else
    transmittance = mix(transmittance, 1.0, cave);
#endif
    vec3 fogged = mix(inscatter, scene, transmittance);
#ifdef BORDER_FOG
    float border = smoothstep(fogEnd * 0.85, fogEnd, distance);
    return mix(fogged, skyRadiance(viewDir), border);
#else
    return fogged;
#endif
}

#endif

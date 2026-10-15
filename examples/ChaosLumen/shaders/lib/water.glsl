#ifndef LIB_WATER
#define LIB_WATER

#include "/lib/lighting.glsl"

vec3 waterNormal(vec3 world, vec3 worldNormal) {
#ifdef WATER_WAVES
    return lumen_waterNormal(world, worldNormal, frameTimeCounter * WATER_WAVE_SPEED,
            (0.04 + rainStrength * 0.05) * WATER_WAVE_STRENGTH);
#else
    return worldNormal;
#endif
}

vec4 shadeWater(vec3 waterTint, vec4 texel, vec2 lightmapCoord, vec3 viewPosition, vec3 viewNormal, float thickness) {
    vec3 worldNormal = normalize(mat3(gbufferModelViewInverse) * viewNormal);
    vec3 world = lumen_pixelSnap(lumen_toWorld(viewPosition), worldNormal);
    vec3 normal = normalize(mat3(gbufferModelView) * waterNormal(world, worldNormal));
    vec3 viewDir = normalize(viewPosition);
    float skyLight = clamp((lightmapCoord.y - 1.0 / 32.0) * 16.0 / 15.0, 0.0, 1.0);

    vec3 tint = vec3(waterTint.r, max(waterTint.g, 0.39), waterTint.b);
    tint = tint * (2.0 - tint) * vec3(1.0, 0.85, 0.8) * vec3(WATERCOLOR_R, WATERCOLOR_G, WATERCOLOR_B);
    vec3 surface = shade(texel.rgb * texel.rgb * tint, lightmapCoord, viewPosition, viewNormal, MATERIAL_SOLID, 1.0,
            0.0);
    float facing = max(dot(-viewDir, normal), 0.0);
    float fresnel = lumen_waterFresnel(facing);
    vec3 reflected = reflect(viewDir, normal);
    vec3 reflection = dimension == 0 ? skyRadiance(reflected) * WATER_SKY_REFLECTION * skyLight * skyLight
            : lumen_toLinear(fogColor) * 0.3;

    vec3 lightDir = normalize(shadowLightPosition);
#ifdef SUN_GLINT
    float specular = lumen_sunGlint(mat3(gbufferModelViewInverse) * reflected, mat3(gbufferModelViewInverse) * lightDir,
            SUN_PATH_ROTATION) * 4.0;
    if (dimension == 0 && specular > 0.001) {
        vec3 feet = (gbufferModelViewInverse * vec4(viewPosition, 1.0)).xyz;
        specular *= shadowVisibility(feet, worldNormal, 1.0, 1.0, 1.0) * smoothstep(0.6, 0.9, skyLight);
    } else {
        specular = 0.0;
    }
#else
    float specular = 0.0;
#endif

    float opacity = lumen_waterOpacity(texel.a, thickness, facing, WATER_ALPHA);
    if (isEyeInWater == 1) {
        fresnel = 1.0 - facing * 0.7;
        reflection = waterFogColor(skyLight) * 1.5;
        opacity = WATER_ALPHA;
    }
    return vec4(mix(surface, reflection, fresnel) + lightColor() * specular, opacity);
}

#endif

#ifndef LIB_WATER
#define LIB_WATER

#include "/lib/lighting.glsl"

vec3 waterNormal(vec3 world, vec3 worldNormal) {
#ifdef WATER_WAVES
    return avel_waterNormal(world, worldNormal, frameTimeCounter * WATER_WAVE_SPEED,
            (0.04 + rainStrength * 0.05) * WATER_WAVE_STRENGTH);
#else
    return worldNormal;
#endif
}

// Biome hue at unchanged luminance, so grazing reflections keep the water temperature visible.
vec3 waterReflectionHue(vec3 waterTint) {
    vec3 tint = waterTint * vec3(WATERCOLOR_R, WATERCOLOR_G, WATERCOLOR_B);
    return mix(vec3(1.0), tint / max(dot(tint, vec3(0.2126, 0.7152, 0.0722)), 0.001), WATER_REFLECTION_TINT);
}

vec4 shadeWater(vec3 waterTint, vec4 texel, vec2 lightmapCoord, vec3 viewPosition, vec3 viewNormal, float thickness) {
    vec3 worldNormal = normalize(mat3(gbufferModelViewInverse) * viewNormal);
    vec3 world = avel_pixelSnap(avel_toWorld(viewPosition), worldNormal);
    vec3 normal = normalize(mat3(gbufferModelView) * waterNormal(world, worldNormal));
    vec3 viewDir = normalize(viewPosition);
    float skyLight = clamp((lightmapCoord.y - 1.0 / 32.0) * 16.0 / 15.0, 0.0, 1.0);

    vec3 tint = waterTint * vec3(WATERCOLOR_R, WATERCOLOR_G, WATERCOLOR_B);
    vec3 surface = shade(texel.rgb * texel.rgb * tint, lightmapCoord, viewPosition, viewNormal, MATERIAL_SOLID, 1.0,
            0.0);
    float depthFade = isEyeInWater == 0 ? 1.0 - exp(-max(thickness, 0.0) * WATER_DEPTH_DARKENING) : 0.0;
    surface = mix(surface, waterFogColor(skyLight), depthFade);
    float facing = max(dot(-viewDir, normal), 0.0);
    float fresnel = avel_waterFresnel(facing);
    vec3 reflected = reflect(viewDir, normal);
    vec3 reflection = (dimension == 0 ? skyRadiance(reflected) * WATER_SKY_REFLECTION * skyLight * skyLight
            : avel_toLinear(fogColor) * 0.3) * waterReflectionHue(waterTint);

    vec3 lightDir = normalize(shadowLightPosition);
#ifdef SUN_GLINT
    float specular = avel_sunGlint(mat3(gbufferModelViewInverse) * reflected, mat3(gbufferModelViewInverse) * lightDir,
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

    // Thickness goes through depthFade alone; passing it here too would stack a second, fixed depth opacity.
    float opacity = mix(avel_waterOpacity(texel.a, 0.0, facing, WATER_ALPHA), 1.0, depthFade);
    if (isEyeInWater == 1) {
        fresnel = 1.0 - facing * 0.7;
        reflection = waterFogColor(skyLight) * 1.5;
        opacity = WATER_ALPHA;
    }
    return vec4(mix(surface, reflection, fresnel) + lightColor() * specular, opacity);
}

#endif

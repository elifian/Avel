#ifndef LIB_SKY
#define LIB_SKY

#include "/lib/common.glsl"

vec3 timeTint(vec3 morning, vec3 noon, vec3 night, vec3 rain) {
    vec3 tint = mix(night, mix(morning, noon, sqrt(clamp(lumen_sunHeight(), 0.0, 1.0))), lumen_daylight());
    return mix(tint, rain, rainStrength);
}

vec3 lightTint() {
    return timeTint(vec3(LIGHT_MORNING_R, LIGHT_MORNING_G, LIGHT_MORNING_B) * LIGHT_MORNING_I,
            vec3(LIGHT_NOON_R, LIGHT_NOON_G, LIGHT_NOON_B) * LIGHT_NOON_I,
            vec3(LIGHT_NIGHT_R, LIGHT_NIGHT_G, LIGHT_NIGHT_B) * LIGHT_NIGHT_I,
            vec3(LIGHT_RAIN_R, LIGHT_RAIN_G, LIGHT_RAIN_B) * LIGHT_RAIN_I);
}

vec3 atmosphereTint() {
    return timeTint(vec3(ATM_MORNING_R, ATM_MORNING_G, ATM_MORNING_B) * ATM_MORNING_I,
            vec3(ATM_NOON_R, ATM_NOON_G, ATM_NOON_B) * ATM_NOON_I,
            vec3(ATM_NIGHT_R, ATM_NIGHT_G, ATM_NIGHT_B) * ATM_NIGHT_I,
            vec3(ATM_RAIN_R, ATM_RAIN_G, ATM_RAIN_B) * ATM_RAIN_I);
}

vec3 sunColor() {
    return mix(vec3(1.0, 0.88, 0.74) * 2.6, vec3(1.0, 0.58, 0.24) * 2.3, lumen_sunsetAmount());
}

vec3 moonColor() {
    return vec3(0.4, 0.52, 0.85) * 0.32 * lumen_moonBrightness();
}

vec3 lightColor() {
    return mix(moonColor(), sunColor(), lumen_daylight()) * (1.0 - rainStrength * 0.85) * lightTint();
}

vec3 netherFogColor() {
    float known = inNetherWastes + inCrimsonForest + inWarpedForest + inBasaltDeltas + inSoulValley;
    vec3 modded = fogColor * 0.6 + 0.2 * normalize(fogColor + 0.0001);
    vec3 biomes = inNetherWastes * vec3(0.4, 0.14, 0.06) + inCrimsonForest * vec3(0.36, 0.07, 0.05)
            + inWarpedForest * vec3(0.18, 0.1, 0.25) + inBasaltDeltas * vec3(0.25, 0.235, 0.23)
            + inSoulValley * vec3(0.1, 0.24, 0.24);
    return lumen_toLinear(mix(modded, biomes, clamp(known, 0.0, 1.0)));
}

vec3 biomeHaze() {
    vec3 haze = vec3(1.0);
#ifdef BIOME_ATMOSPHERE
    haze = mix(haze, vec3(1.05, 0.8, 0.55), biomeDry);
    haze = mix(haze, vec3(0.62, 0.78, 0.55), biomeHumid);
    haze = mix(haze, vec3(0.82, 0.92, 1.1), biomeCold);
#endif
    return haze;
}

const vec3 LIGHTNING_COLOR = vec3(0.55, 0.6, 0.8);

float lightningFlash() {
    if (lightningBoltPosition.w <= 0.0 || dimension != 0) {
        return 0.0;
    }
    float flicker = 0.65 + 0.35 * lumen_hash12(vec2(floor(frameTimeCounter * 12.0), 7.1));
    float near = 0.35 + 0.65 / (1.0 + length(lightningBoltPosition.xyz) / 48.0);
    return flicker * near * (lumenFlashProtection == 1 ? 0.25 : 1.0);
}

vec3 skyRadiance(vec3 viewDir) {
    vec3 up = normalize(upPosition);
    float height = dot(viewDir, up);
    float day = lumen_daylight();
    float sunset = lumen_sunsetAmount();
    float towardSun = max(dot(viewDir, normalize(sunPosition)), 0.0);
    float towardMoon = max(dot(viewDir, normalize(moonPosition)), 0.0);

    vec3 dayZenith = mix(vec3(0.2, 0.38, 1.1), lumen_toLinear(skyColor), 0.3);
    vec3 dayHorizon = vec3(0.8, 0.95, 1.4) * biomeHaze() * (1.0 + towardSun * towardSun * 0.3);
    vec3 zenith = mix(vec3(0.0015, 0.0025, 0.007), dayZenith, day);
    vec3 horizon = mix(vec3(0.006, 0.009, 0.018), dayHorizon, day);
    vec3 sunsetGlow = mix(vec3(0.62, 0.38, 0.24), vec3(1.4, 0.78, 0.32), pow(towardSun, 2.0));
    horizon = mix(horizon, sunsetGlow * (0.45 + 1.4 * pow(towardSun, 4.0)), sunset * 0.85);
    zenith = mix(zenith, vec3(0.24, 0.24, 0.3) * (0.6 + 0.8 * towardSun), sunset * 0.45);

    float band = pow(1.0 - clamp(height, 0.0, 1.0), mix(mix(3.2, 1.6, day), 1.9, towardSun * towardSun));
    vec3 color = mix(zenith, horizon, band);
    color = mix(color, horizon * 0.35, smoothstep(0.0, -0.3, height));
    float halo = 0.075 / (1.0 - 0.925 * towardSun * towardSun * towardSun) - 0.075;
    color += sunColor() * (halo * 0.12 + pow(towardSun, 48.0) * 0.35) * max(day, sunset);
    color += vec3(0.05, 0.07, 0.12) * pow(towardMoon, 24.0) * lumen_moonBrightness() * (1.0 - day);

    vec3 overcast = vec3(lumen_luminance(color)) * vec3(0.85, 0.9, 1.0) * 0.6;
    return mix(color, overcast, rainStrength * 0.85) * atmosphereTint() + LIGHTNING_COLOR * 0.5 * lightningFlash();
}

const vec3 END_SKY_COLOR = vec3(0.07, 0.026, 0.15);

vec3 endSkyGlow(vec3 worldDir) {
    float horizon = 1.0 - abs(worldDir.y);
    float below = mix(0.6, 1.0, smoothstep(-0.3, 0.0, worldDir.y));
    return END_SKY_COLOR * (1.0 + 1.6 * horizon * horizon * horizon) * below;
}

vec3 endSky(vec3 worldDir) {
    vec3 color = endSkyGlow(worldDir);
    float horizon = 1.0 - abs(worldDir.y);
#ifdef STARS
    vec2 cell = floor(worldDir.xz / (abs(worldDir.y) + length(worldDir.xz)) * 332.8);
    cell += worldDir.y < 0.0 ? 4099.0 : 0.0;
    float star = lumen_hash12(cell) * lumen_hash12(cell + 102.4) * lumen_hash12(cell + 235.5);
    star = max(star - 0.7, 0.0);
    color += END_SKY_COLOR * star * star * 3000.0 * (min(horizon * horizon + 0.015, 0.05) + 0.015) * STAR_BRIGHTNESS;
#endif
    return color;
}

vec3 waterFogColor(float skyLight) {
    return vec3(0.02, 0.085, 0.11) * vec3(UNDERWATERCOLOR_R, UNDERWATERCOLOR_G,
            UNDERWATERCOLOR_B) * (0.15 + 0.85 * skyLight * max(lumen_daylight(), 0.1)) + 0.002;
}

const vec3 AURORA_TOP[5] = vec3[5](vec3(7.0, 2.2, 12.0), vec3(3.0, 9.0, 6.0), vec3(14.0, 1.5, 2.5),
        vec3(4.0, 3.0, 14.0), vec3(12.0, 2.0, 9.0));
const vec3 AURORA_BOTTOM[5] = vec3[5](vec3(6.0, 16.0, 12.0), vec3(3.0, 17.0, 7.0), vec3(9.0, 8.0, 3.0),
        vec3(2.0, 9.0, 16.0), vec3(4.0, 14.0, 8.0));

float auroraAmount() {
#if AURORA == 0
    return 0.0;
#else
#if AURORA == 1
    if (lumen_hash12(vec2(float(worldDay), 17.0)) > mix(0.18, 0.55, biomeCold)) {
        return 0.0;
    }
#endif
    return clamp(1.0 - lumen_daylight() * 2.0 - rainStrength, 0.0, 1.0);
#endif
}

int auroraType() {
    return int(lumen_hash12(vec2(float(worldDay), 53.0)) * 4.999);
}

vec3 auroraColor() {
    int type = auroraType();
    return (AURORA_TOP[type] * 0.35 + AURORA_BOTTOM[type] * 0.65) / 16.0;
}

vec3 aurora(vec3 worldDir, float dither) {
    float amount = auroraAmount();
    float visibility = (sqrt(clamp(worldDir.y * 1.5 - 0.225, 0.0, 1.0)) + amount - 1.0) * (1.0 - worldDir.y * 0.9);
    if (amount <= 0.0 || visibility <= 0.0) {
        return vec3(0.0);
    }
    float night = float(worldDay);
    int type = auroraType();
    vec3 top = AURORA_TOP[type];
    vec3 bottom = AURORA_BOTTOM[type];
    float strength = 0.6 + 0.7 * lumen_hash12(vec2(night, 91.0));
    const int samples = 20;
    vec2 plane = worldDir.xz / worldDir.y;
    vec2 drift = cameraPosition.xz * 0.0075 + vec2(frameTimeCounter * 0.04, 0.0) + lumen_hash12(vec2(night,
            7.0)) * 300.0;
    float animation = frameTimeCounter * 0.13;
    vec3 light = vec3(0.0);
    for (int i = 0; i < samples; i++) {
        float layer = pow((float(i) + dither + 5.0) / float(samples + 5), 2.0);
        vec2 cell = floor(plane * (0.8 + layer) * 11.0 + drift);
        float ridge = 1.0 - 2.0 * abs(lumen_valueNoise(cell * 0.09) - 0.5);
        ridge *= ridge;
        ridge *= ridge;
        ridge *= ridge;
        ridge *= ridge;
        float curtain = ridge * pow(lumen_valueNoise(cell * 8.96 + animation), 1.5);
        float near = 1.0 - layer;
        light += curtain * near * mix(top, bottom, pow(near, 4.0));
    }
    return light * strength * AURORA_BRIGHTNESS * 0.18 * visibility / float(samples);
}

#endif

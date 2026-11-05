#ifndef LIB_LIGHTING
#define LIB_LIGHTING

#include "/lib/common.glsl"
#include "/lib/sky.glsl"
#include "/avel/shadow.glsl"
#include "/avel/lighting.glsl"

uniform sampler2D shadowtex0;
uniform sampler2DShadow shadowtex1;
uniform int renderStage;
uniform float screenBrightness;

float shadowVisibility(vec3 feet, vec3 worldNormal, float bias, float softness, float outside) {
#ifdef SHADOWS
    float distance = length(feet);
    if (distance > SHADOW_DISTANCE * 0.95) {
        return outside;
    }
    bool isHand = renderStage == MC_RENDER_STAGE_HAND_SOLID || renderStage == MC_RENDER_STAGE_HAND_TRANSLUCENT;
    float noise = avel_screenNoise(gl_FragCoord.xy);
    int rings = 2;
#if PIXEL_SHADOWS > 0
    if (!isHand) {
        vec3 world = feet + cameraPosition + worldNormal * (0.5 / float(PIXEL_SHADOWS));
        vec3 cell = floor(world * float(PIXEL_SHADOWS));
        noise = fract(sin(dot(mod(cell, 4096.0), vec3(12.9898, 78.233, 37.719))) * 43758.5453);
        rings = 4;
        feet = (cell + 0.5) / float(PIXEL_SHADOWS) - cameraPosition;
        feet += worldNormal * (0.5 / float(PIXEL_SHADOWS) + distance * 0.002) * bias;
    } else {
        feet += worldNormal * 0.04 * bias;
    }
#else
    feet += worldNormal * (0.04 + distance * 0.003) * bias;
#endif
    vec4 clip = shadowProjection * (shadowModelView * vec4(feet, 1.0));
    vec3 coord = avel_distortShadow(clip.xyz, SHADOW_DISTORTION) * 0.5 + 0.5;
    if (any(lessThan(coord, vec3(0.0))) || any(greaterThan(coord, vec3(1.0)))) {
        return outside;
    }
    coord.z -= 0.0002;
#if PIXEL_SHADOWS > 0
    float radius = (isHand ? SHADOW_SOFTNESS * 3.5 : SHADOW_SOFTNESS * 1.5) * softness / float(SHADOW_RESOLUTION);
#else
    float radius = SHADOW_SOFTNESS * 3.5 * softness / float(SHADOW_RESOLUTION);
#endif
    float sum = 0.0;
    for (int i = 0; i < rings; i++) {
        float x = noise + float(i);
        float angle = fract(x * 2.427) * 3.1415927;
        vec2 offset = vec2(cos(angle), sin(angle)) * (x / float(rings)) * radius;
        sum += texture(shadowtex1, vec3(coord.xy + offset, coord.z));
        sum += texture(shadowtex1, vec3(coord.xy - offset, coord.z));
    }
    float fade = smoothstep(SHADOW_DISTANCE * 0.75, SHADOW_DISTANCE * 0.95, distance);
    return mix(sum / float(rings * 2), outside, fade);
#else
    return outside;
#endif
}

// Per-channel weight of WATER_DEPTH_DARKENING: red fades first, so deep floors turn blue-green.
const vec3 WATER_ABSORPTION = vec3(3.75, 1.125, 0.75);

// Water writes only shadowtex0, so the depth gap between it and the receiver is the sun's path under water.
vec3 sunThroughWater(vec3 feet) {
#ifdef SHADOWS
    float distance = length(feet);
    if (distance > SHADOW_DISTANCE * 0.95) {
        return vec3(1.0);
    }
    vec4 clip = shadowProjection * (shadowModelView * vec4(feet, 1.0));
    vec3 coord = avel_distortShadow(clip.xyz, SHADOW_DISTORTION) * 0.5 + 0.5;
    if (any(lessThan(coord, vec3(0.0))) || any(greaterThan(coord, vec3(1.0)))) {
        return vec3(1.0);
    }
    ivec2 texel = min(ivec2(coord.xy * vec2(textureSize(shadowtex0, 0))), textureSize(shadowtex0, 0) - 1);
    float path = max(coord.z - texelFetch(shadowtex0, texel, 0).r, 0.0) * 8.0 / abs(shadowProjection[2][2]);
    float fade = smoothstep(SHADOW_DISTANCE * 0.75, SHADOW_DISTANCE * 0.95, distance);
    return mix(exp(-WATER_ABSORPTION * WATER_DEPTH_DARKENING * path), vec3(1.0), fade);
#else
    return vec3(1.0);
#endif
}

float caustics(vec3 world) {
    vec2 p = world.xz * 0.6 + world.y * 0.2;
    float t = frameTimeCounter * 0.8;
    float a = avel_valueNoise(p + vec2(t, t * 0.7));
    float b = avel_valueNoise(p * 1.7 - vec2(t * 0.6, t * 0.9));
    float ridge = clamp(1.0 - abs(a - b) * 2.5, 0.0, 1.0);
    return 0.45 + pow(ridge, 6.0) * 2.2;
}

const vec3 TORCH_COLOR = vec3(0.1775, 0.104, 0.077) * vec3(BLOCKLIGHT_R, BLOCKLIGHT_G, BLOCKLIGHT_B);

vec3 sunlightColor(float noon, float sunVisibility, float brightness) {
    vec3 day = mix(pow(vec3(0.64, 0.45, 0.3), vec3(2.5 - noon)) * 5.0, vec3(1.3325, 1.1275, 0.76875), noon);
    vec3 clear = mix(vec3(0.135, 0.126, 0.18) * (0.4 + brightness * 0.4), day, sunVisibility);
    vec3 rain = mix(vec3(0.03, 0.035, 0.05) * (0.5 + 0.5 * brightness), vec3(0.1785, 0.136 + noon * 0.02,
            0.1105 + noon * 0.06), sunVisibility) * 2.5;
    return mix(clear, rain, rainStrength);
}

vec3 skylightColor(float noon, float sunVisibility, float brightness) {
    vec3 noonAmbient = pow(skyColor, vec3(0.75)) * 0.85 * biomeHaze() * atmosphereTint();
    vec3 day = mix(noonAmbient * vec3(1.15, 0.874, 0.722), noonAmbient, noon);
    vec3 clear = mix(vec3(0.081, 0.108, 0.153) * (1.55 + brightness * 0.77), day, sunVisibility);
    vec3 rain = mix(vec3(0.16, 0.2, 0.3) * (0.75 + 0.6 * brightness), vec3(0.2, 0.2, 0.25) * (1.8 + 0.5 * brightness),
            sunVisibility);
    return mix(clear, rain, rainStrength);
}

vec3 shade(vec3 albedo, vec2 lightmapCoord, vec3 viewPosition, vec3 viewNormal, int material, float ao,
        float smoothness) {
    vec2 light = avel_lightLevels(lightmapCoord);
    vec3 feet = (gbufferModelViewInverse * vec4(viewPosition, 1.0)).xyz;
    vec3 worldNormal = normalize(mat3(gbufferModelViewInverse) * viewNormal);
    float distance = length(feet);
    float brightness = clamp(screenBrightness, 0.0, 1.0);
    bool foliage = material == MATERIAL_PLANT;
    bool subsurface = foliage || material == MATERIAL_LEAVES;

    float blockCurve = avel_blockLightCurve(light.x, foliage, brightness);
    vec3 blockLight = blockCurve * TORCH_COLOR;
#ifdef BLOCKLIGHT_FLICKER
    float t = frameTimeCounter;
    blockLight *= 0.92 + 0.16 * avel_valueNoise(vec2(t * 7.0, floor(dot(floor(feet + cameraPosition), vec3(1.0, 17.0,
            289.0)) / 4096.0)));
#endif
    ao = pow(max(ao, 1e-4), AO_STRENGTH);
    float held = float(max(heldBlockLightValue, heldBlockLightValue2)) * 0.47 / (length(feet + vec3(0.0, 0.7,
            0.0)) + 6.0);
    held *= held;
    vec3 heldLight = TORCH_COLOR / avel_luminance(TORCH_COLOR) * held * held;
    vec3 minimum = vec3(0.45, 0.475, 0.6) * (0.005625 + brightness * 0.043) * MIN_LIGHT + nightVision * 0.3;

    if (dimension == -1 || dimension == 1) {
        vec3 ambient = dimension == -1 ? (avel_toLinear(fogColor) * 0.5 + vec3(0.12, 0.06, 0.04)) * NETHER_AMBIENT
                : vec3(0.12, 0.09, 0.18) * END_AMBIENT;
        blockLight = sqrt(blockLight * blockLight + heldLight * heldLight) * BLOCK_LIGHT;
        return avel_toLinear(albedo * sqrt(blockLight + pow(ambient, vec3(1.0 / 1.1)) + minimum));
    }

    vec3 viewDir = normalize(viewPosition);
    vec3 lightDir = normalize(shadowLightPosition);
    float sunUp = dot(normalize(sunPosition), normalize(upPosition));
    float noon = sqrt(max(sunUp, 0.0));
    float sunRise = clamp(sunUp + 0.0625, 0.0, 0.125) / 0.125;
    float sunVisibility = sunRise * sunRise;
    float shadowTime = (sunRise - 0.5) * (sunRise - 0.5) * 4.0;
    shadowTime *= shadowTime;

    float skyLight = light.y * light.y * (3.0 - 2.0 * light.y);
    float skyLight2 = light.y * light.y;
    vec3 sunlight = sunlightColor(noon, sunVisibility, brightness) * SUN_LIGHT * lightTint();
    vec3 ambient = skylightColor(noon, sunVisibility, brightness) * AMBIENT;

    float NdotL = dot(viewNormal, lightDir);
    float lit = subsurface ? 1.0 : max(NdotL + 0.4, 0.0) * 0.714;
    float shadow = 0.0;
    float subsurfaceHighlight = 0.0;
    if (lit > 0.0001) {
        float skyShadow = skyLight2 * skyLight2;
        vec3 shadowFeet = material == MATERIAL_LEAVES ? feet + mat3(gbufferModelViewInverse) * lightDir * 0.6 : feet;
        float visibility = shadowVisibility(shadowFeet, worldNormal, subsurface ? 0.0 : 1.0, foliage ? 3.0 : 1.0,
                skyShadow * skyShadow);
        if (isEyeInWater == 1) {
            visibility *= mix(1.0, caustics(feet + cameraPosition), sunVisibility * (1.0 - rainStrength));
        }
        shadow = mix(SHADOW_BRIGHTNESS, 1.0, visibility) * smoothstep(0.0, 0.125, light.y);
        if (subsurface && isEyeInWater == 0) {
            subsurfaceHighlight = pow(max(dot(viewDir, lightDir), 0.0), 10.0) * (foliage ? 0.8 : 0.6);
        }
        if (foliage) {
            shadow *= 1.0 + 0.004 * noon * max(80.0 - distance, 0.0);
        }
        shadow *= lit * shadowTime;
        sunlight *= sunThroughWater(shadowFeet);
    }
    bool hand = renderStage == MC_RENDER_STAGE_HAND_SOLID || renderStage == MC_RENDER_STAGE_HAND_TRANSLUCENT;
    if (hand) {
        shadow *= 0.5;
    }
    float shadowAmount = min(shadow, 1.0);

    float ambientAmount = mix(skyLight, skyLight * skyLight * skyLight, rainStrength);
    if (isEyeInWater != 1) {
        float daylightBlock = (sunVisibility * 0.4 + 0.6 - 0.6 * (1.0 - noon) * (1.0 - noon)) * (6.0
                - 5.0 * rainStrength);
        daylightBlock *= skyLight2 + skyLight2 * 2.0 * shadowAmount * shadowAmount;
        blockLight *= pow(blockCurve / 60.0 + 0.001, 0.09 * daylightBlock);
        float fogBoost = 1.0 + max(96.0 - distance, 0.0) * (0.002 * (1.0 - sunVisibility) + 0.00104 * rainStrength)
                - 0.1 * rainStrength;
        ambientAmount *= fogBoost;
        sunlight *= fogBoost;
    }
    if (hand) {
        blockLight *= 0.5;
        heldLight *= 2.0;
        ambientAmount *= 1.3;
    }
    blockLight = sqrt(blockLight * blockLight + heldLight * heldLight) * BLOCK_LIGHT;

    float directionShade = 1.0;
    if (!foliage) {
        float absNorth = abs(worldNormal.z);
        float absEast = worldNormal.x * worldNormal.x;
        directionShade = (0.75 + 0.25 * worldNormal.y) * (1.0 - 0.1 * absEast) * (1.0 + 0.075 * absNorth);
        sunlight *= 1.0 + absEast * 0.75;
        ambient = mix(ambient, sunlight, (subsurface ? 0.11 : 0.05) * absNorth * skyLight2);
        if (!subsurface) {
            sunlight *= 1.0 + pow(noon, 20.0) * (absNorth * absNorth * 0.8 - absEast * 0.2);
        }
    }

    vec3 scene = sunlight * shadow + ambient * ambientAmount + LIGHTNING_COLOR * 1.2 * lightningFlash() * skyLight2;
    if (subsurface) {
        ao = mix(min(ao * 1.15, 1.0), 1.0, shadowAmount);
    } else {
        ao = min(ao + 0.08, 1.0);
        float lift = noon * skyLight2 * skyLight2;
        ao = pow(ao * sqrt(ao), 1.0 + dot(scene, scene) * 0.02 + max(worldNormal.y, 0.0) * (0.15 + 0.25 * lift * lift));
        ao = ao * 0.9 + 0.1;
    }

    float highlightStrength = 1.0;
    if (material == MATERIAL_LEAVES) {
        float green = albedo.g - 0.15 * (albedo.r + albedo.b);
        float leafFactor = min(green * green * 2.5, 1.0);
        smoothness = leafFactor * 0.4;
        float edge = clamp(1.0 + dot(viewNormal, viewDir), 0.0, 1.0);
        edge *= edge;
        highlightStrength = (leafFactor * 4.0 + 2.0) * (1.0 - edge * edge);
    }
    float specular = foliage ? 0.0 : avel_specularHighlight(viewNormal, viewDir, lightDir, max(NdotL, 0.0),
            smoothness) * highlightStrength;
    vec3 highlightColor = normalize(pow(sunlight, vec3(0.37))) * (0.3 + 1.5 * sunVisibility) * (1.0
            - 0.85 * rainStrength);
    vec3 highlight = (isEyeInWater != 1 ? vec3(shadow) : pow(vec3(shadow), vec3(0.25)) * 0.35) * (subsurfaceHighlight
            + specular) * highlightColor;

    float wet = wetness * smoothstep(0.85, 0.97, light.y) * max(worldNormal.y, 0.0);
    albedo *= 1.0 - wet * 0.35;

    float occlusion = directionShade * ao;
    vec3 diffuse = sqrt(max(occlusion * occlusion * (blockLight + scene * scene + minimum * (1.0 - skyLight)), 0.0));
    return avel_toLinear(albedo * diffuse + highlight);
}

const float BUBBLE_CYCLE = 4.0;
const float BUBBLE_CELL = 8.0;

vec2 lavaBubble(vec3 world) {
    vec2 texel = floor(world.xz * 16.0) + 0.5;
    vec2 cell = floor(texel / BUBBLE_CELL);
    float seed = avel_hash12(cell + floor(world.y) * 7.13);
    float time = frameTimeCounter / BUBBLE_CYCLE + seed;
    if (avel_hash12(cell + floor(time) * vec2(3.7, 11.3)) < 0.96) {
        return vec2(0.0);
    }
    float life = fract(time) * 3.0;
    if (life >= 1.0) {
        return vec2(0.0);
    }
    vec2 center = cell * BUBBLE_CELL + 2.5 + floor(vec2(seed, fract(seed * 37.0)) * 3.0);
    float radius = mix(0.6, 1.8, sqrt(life));
    float d = length(texel - center);
    float fade = 1.0 - smoothstep(0.8, 1.0, life);
    return vec2(step(d, radius), step(radius - 1.0, d) * step(d, radius)) * fade;
}

vec3 lavaColor(vec3 albedo, vec3 world, vec3 worldNormal) {
    float heat = avel_luminance(albedo);
    vec3 hot = albedo * 1.6 * (1.0 + heat * heat * 1.5);
#ifdef LAVA_BUBBLES
    if (worldNormal.y > 0.5) {
        vec2 bubble = lavaBubble(world);
        hot = hot * (1.0 - bubble.x * 0.35) + vec3(1.9, 0.75, 0.1) * bubble.y;
    }
#endif
    return hot;
}

vec3 emission(vec3 albedo) {
    float brightness = avel_luminance(albedo);
    return albedo * brightness * brightness * 6.0 * EMISSION_STRENGTH;
}

#endif

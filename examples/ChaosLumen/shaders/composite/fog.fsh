#version 450 core

#include "/lib/clouds.glsl"

uniform sampler2D depthtex0;

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;

vec2 mediumDistortion(vec2 uv) {
#ifdef UNDERWATER_DISTORTION
    float t = frameTimeCounter;
    if (isEyeInWater == 1) {
        return uv + vec2(sin(uv.y * 24.0 + t * 2.0), cos(uv.x * 20.0 + t * 1.7)) * 0.0025;
    }
    if (isEyeInWater == 2) {
        return uv + vec2(sin(uv.y * 40.0 + t * 6.0), cos(uv.x * 36.0 + t * 5.0)) * 0.006;
    }
#endif
    return uv;
}

float stormNoise(vec3 p) {
    vec3 cell = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return texture(stormNoiseTex, (cell + f + 0.5) / 64.0).r;
}

vec3 ashColor() {
    vec3 fog = netherFogColor();
    return mix(vec3(lumen_luminance(fog)), fog, 0.2) * 3.0;
}

float ashHaze(vec3 worldDir, float sceneDistance, float maxDistance) {
    const float LOWER_ALTITUDE = 28.0;
    const float HEIGHT = 200.0;
    const int SEGMENTS = 6;
    float reach = min(maxDistance, 192.0);
    vec3 wind = vec3(frameTimeCounter * 0.4, -frameTimeCounter * 0.8, frameTimeCounter * 0.25);
    float density = 0.0;
    float start = 0.0;
    for (int i = 1; i <= SEGMENTS && start < sceneDistance; i++) {
        float t = float(i) / float(SEGMENTS);
        float end = min(reach * t * t, sceneDistance);
        float along = (start + end) * 0.5;
        vec3 tracePosition = cameraPosition + worldDir * along;
        float altitude = abs(tracePosition.y - LOWER_ALTITUDE) * (tracePosition.y < LOWER_ALTITUDE ? 10.0 : 1.0);
        altitude = 1.0 - min(altitude / HEIGHT, 1.0);
        float cloud = stormNoise((tracePosition - wind) * vec3(0.04, 0.02, 0.04));
        density += smoothstep(0.25, 0.85, cloud) * altitude * sqrt(max(1.0 - along / reach, 0.0)) * (end - start);
        start = end;
    }
    return min(density * 0.004 * NETHER_STORM_DENSITY, 1.0);
}

vec4 driftingFlakes(vec3 worldDir, float sceneDistance, float riseSpeed, float chance, vec3 tint, vec3 sparkTint) {
    const int LAYERS = 4;
    vec4 flakes = vec4(0.0);
    for (int i = 0; i < LAYERS; i++) {
        float layerDistance = 2.5 * exp2(float(i));
        if (layerDistance > sceneDistance) {
            break;
        }
        float cellSize = layerDistance * 0.08;
        vec3 drift = vec3(sin(frameTimeCounter * 0.3 + float(i)) * 0.6, frameTimeCounter * riseSpeed, 0.3);
        vec3 field = cameraPosition - drift;
        vec3 cell = floor((field + worldDir * layerDistance) / cellSize);
        vec2 key = cell.xy + cell.z * vec2(37.1, 91.7) + float(i) * 17.3;
        if (lumen_hash12(key) > chance) {
            continue;
        }
        vec3 jitter = vec3(lumen_hash12(key + 3.1), lumen_hash12(key + 7.7), lumen_hash12(key + 11.3));
        vec3 flake = (cell + 0.15 + jitter * 0.7) * cellSize - field;
        float along = dot(flake, worldDir);
        if (along <= 0.0 || along > sceneDistance) {
            continue;
        }
        float radius = along * 0.0035;
        float coverage = 1.0 - smoothstep(radius * 0.4, radius, length(flake - worldDir * along));
        coverage *= 1.0 - smoothstep(cellSize * 0.4, cellSize, abs(along - layerDistance));
        vec3 color = lumen_hash12(key + 23.9) < 0.08 ? sparkTint : tint;
        flakes.rgb = mix(flakes.rgb, color, coverage * (1.0 - flakes.a));
        flakes.a += coverage * (1.0 - flakes.a);
    }
    return flakes;
}

float beamNoise(vec2 plane, float wind) {
    return (lumen_valueNoise(plane * 0.0157 - wind) * 0.5 + lumen_valueNoise(plane * 0.0039 + wind * 0.5) * 2.0
            + lumen_valueNoise(plane * 0.063 - wind) * 0.5) / 3.0;
}

vec3 enderBeams(vec3 worldDir, float sceneDistance) {
    const int SAMPLES = 24;
    const float MAX_DISTANCE = 1536.0;
    const float CENTER_ALTITUDE = 68.0;
    const vec3 PURPLE = vec3(0.247, 0.105, 0.963) * 2.5;
    const vec3 ORANGE = vec3(1.0, 0.3, 0.0) * 300.0;
    float wind = frameTimeCounter * 0.128;
    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float rayEnd = min(sceneDistance, MAX_DISTANCE);
    float lastWeight = 0.0;
    vec3 beams = vec3(0.0);
    for (int i = 0; i < SAMPLES; i++) {
        float t = (float(i) + dither) / float(SAMPLES);
        float next = min(MAX_DISTANCE * t * t, rayEnd);
        float weight = smoothstep(0.0, 1.0, pow(next / MAX_DISTANCE, 0.55));
        float slice = weight - lastWeight;
        lastWeight = weight;
        vec3 position = worldDir * next;
        float horizontal = length(position.xz);
        vec2 plane = position.xz + cameraPosition.xz;
        float noise = beamNoise(plane, wind);
        float fire = lumen_valueNoise(plane * 0.009 - wind);
        float spread = (2000.0 * noise * noise + 40.0 * fire) * 0.001 * (250.0 + 0.5 * horizontal);
        float altitude = abs(position.y + cameraPosition.y - CENTER_ALTITUDE);
        float band = 1.0 - 0.5 * smoothstep(0.0, spread, altitude) - 0.5 * smoothstep(0.0, 4.0 * spread, altitude);
        float density = pow((noise * noise * 0.7 + 0.3 * fire) * pow(band, 4.0), 1.75);
        float heat = (fire - 0.5) * (fire - 0.5);
        vec3 tint = PURPLE + ORANGE * (0.0015 + 0.2 * smoothstep(0.0, 256.0, horizontal) * heat * heat);
        beams += density * tint * (1.0 + smoothstep(0.0, 128.0, horizontal)) * slice;
        if (next >= rayEnd) {
            break;
        }
    }
    return beams * 0.25;
}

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
    density *= mix(1.0, 1.3, lumen_sunsetAmount()) * mix(1.6, 1.0, lumen_daylight());
    float cave = lumen_caveFactor();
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

void main() {
    vec2 uv = mediumDistortion(texcoord);
    float depth = texture(depthtex0, uv).r;
    float fogEnd = far;
    bool isSky = depth >= 1.0;
    vec4 view = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 viewPosition = view.xyz / view.w;
    float distance = isSky ? fogEnd : length(viewPosition);
    vec3 viewDir = normalize(viewPosition);

#ifdef BIOME_ATMOSPHERE
    if (!isSky && isEyeInWater == 0 && dimension == 0) {
        float haze = biomeDry * lumen_daylight() * smoothstep(24.0, 96.0, distance) * (1.0 - rainStrength);
        uv.x += sin(uv.y * 180.0 + frameTimeCounter * 5.0) * 0.0012 * haze;
    }
#endif
    vec3 scene = texture(sceneTex, uv).rgb;

    if (isEyeInWater == 1) {
        float sky = float(eyeBrightnessSmooth.y) / 240.0;
        vec3 waterFog = waterFogColor(sky);
        float d = isSky ? 64.0 : distance;
        d *= WATER_FOG_DENSITY;
        scene = scene * exp(-d * vec3(0.24, 0.1, 0.08)) + waterFog * (1.0 - exp(-d * 0.1));
    } else if (isEyeInWater == 2) {
        scene = mix(scene, vec3(1.6, 0.45, 0.06), 1.0 - exp(-(isSky ? 8.0 : distance) * 1.1));
    } else if (isEyeInWater == 3) {
        scene = mix(scene, vec3(0.6, 0.7, 0.8), 1.0 - exp(-(isSky ? 8.0 : distance) * 0.8));
    } else if (dimension == -1) {
        float netherFar = min(fogEnd, 256.0);
        float fogDistance = distance * NETHER_FOG_DENSITY;
        float border = mix(fogDistance / netherFar, fogDistance / 256.0, 0.5);
        border = max(border, smoothstep(fogEnd * 0.6, fogEnd, distance));
        scene = mix(scene, netherFogColor(), isSky ? 1.0 : clamp(border, 0.0, 1.0));
#ifdef NETHER_STORM
        vec3 worldDir = normalize(mat3(gbufferModelViewInverse) * viewDir);
        scene = mix(scene, ashColor(), ashHaze(worldDir, distance, netherFar));
        vec4 flakes = driftingFlakes(worldDir, isSky ? 1e4 : distance, -0.9, 0.45, ashColor(), vec3(2.4, 0.7, 0.12));
        scene = mix(scene, flakes.rgb, flakes.a);
#endif
    } else if (dimension == 1) {
        vec3 worldDir = normalize(mat3(gbufferModelViewInverse) * viewDir);
        if (isSky) {
            scene = endSky(worldDir);
        } else {
            float haze = 1.0 - exp(-distance * 0.002 * END_FOG_DENSITY) + smoothstep(fogEnd * 0.7, fogEnd, distance);
            scene = mix(scene, endSkyGlow(worldDir), clamp(haze, 0.0, 1.0));
        }
        scene += enderBeams(worldDir, isSky ? 1e4 : distance) * END_NEBULA;
#ifdef END_PARTICLES
        vec4 motes = driftingFlakes(worldDir, isSky ? 1e4 : distance, 0.35,
                0.15, vec3(0.5, 0.18, 0.75) * END_PARTICLES_BRIGHTNESS, vec3(1.2, 0.6, 1.4) * END_PARTICLES_BRIGHTNESS);
        scene = mix(scene, motes.rgb, motes.a);
#endif
    } else if (!isSky) {
        scene = atmosphereFog(scene, viewDir, distance, fogEnd);
    }

#ifdef CLOUDS
    if (dimension == 0 && isEyeInWater == 0 && lumen_drawsElement(LUMEN_ELEMENT_CLOUDS)) {
        float cloudHit;
        vec4 cloud = traceClouds(normalize(mat3(gbufferModelViewInverse) * viewDir), isSky ? 1e5 : distance, cloudHit);
        if (cloud.a > 0.0) {
            float haze = 1.0 - exp(-cloudHit / 900.0 * FOG_DENSITY);
            vec3 cloudColor = mix(cloud.rgb, skyRadiance(viewDir), haze * 0.8);
            scene = mix(scene, cloudColor, cloud.a);
        }
    }
#endif

    vec4 weather = texture(weatherTex, uv);
    scene = scene * (1.0 - weather.a) + weather.rgb;

    float dark = max(blindness, darknessFactor);
    if (dark > 0.0) {
        scene *= 1.0 - clamp((distance - 2.0) / 6.0, 0.0, 1.0) * dark;
    }
    color = vec4(scene, 1.0);
}

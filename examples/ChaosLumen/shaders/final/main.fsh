#version 450 core

#include "/lib/sky.glsl"

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;

vec3 tonemap(vec3 x) {
    const float a = 1.05;
    const float hdrMax = 8.0;
    const float mid = 0.25;
    const float b = (-pow(mid, a) + pow(hdrMax, a) * mid) / ((pow(hdrMax, a) - pow(mid, a)) * mid);
    const float c = (pow(hdrMax, a) * pow(mid, a) - pow(hdrMax, a) * pow(mid, a) * mid)
            / ((pow(hdrMax, a) - pow(mid, a)) * mid);
    x = max(x, vec3(0.0));
    float lum = lumen_luminance(x);
    vec3 mapped = pow(x, vec3(a)) / (pow(x, vec3(a)) * b + c);
    mapped = mix(1.055 * pow(mapped, vec3(1.0 / 2.4)) - 0.055, 12.92 * mapped, lessThan(mapped, vec3(0.0031308)));
    mapped = mix(mapped, pow(x, vec3(1.0 / 2.2)), smoothstep(0.1, 0.0, lum) * 0.75 * 0.5 / 0.55);
    mapped = mix(mapped, vec3(1.0), smoothstep(0.0, 16.0, lum));
    mapped = mix(mapped, vec3(lumen_luminance(mapped)), smoothstep(0.1, 0.0, lum) * 0.25);
    return clamp(mapped, 0.0, 1.0);
}

float waterExitMask(vec2 uv) {
    vec2 p = (uv - vec2(0.0, waterExit)) * vec2(0.5 * viewWidth / viewHeight, 0.25 + waterExit * waterExit * 0.25);
    float n = lumen_valueNoise(p * 24.0) * 0.65 + lumen_valueNoise(p * 57.0 + 13.0) * 0.35;
    float wet = min(max(n - (1.0 - sqrt(waterExit)) * 0.7, 0.0) * (1.0 + waterExit), 1.0);
    return sqrt(wet) * 0.3 * smoothstep(0.0, 0.35, waterExit);
}

float pixelSnowflake(vec2 delta, float radius, float melt, float variant) {
    ivec2 pixel = abs(ivec2(floor(delta / radius * 4.5 + 0.5)));
    int ring = max(pixel.x, pixel.y);
    int reach = int(ceil(4.0 * (1.0 - melt)));
    if (ring > reach) {
        return 0.0;
    }
    bool isArm = pixel.x == 0 || pixel.y == 0 || (pixel.x == pixel.y && ring < 4);
    ivec2 barb = variant < 0.5 ? ivec2(1, 3) : ivec2(2, 3);
    bool isBarb = pixel == barb || pixel == barb.yx;
    return isArm || isBarb ? 1.0 : 0.0;
}

vec4 slidingDrop(vec2 uv, vec2 aspect, float density, float salt, float rain) {
    vec2 grid = uv * aspect * density * vec2(1.0, 1.0 / 3.0);
    vec2 cell = floor(grid) + salt;
    float seed = lumen_hash12(cell);
    float cycle = frameTimeCounter / (4.0 + seed * 4.0) + seed * 5.0;
    float age = fract(cycle);
    vec2 key = cell + floor(cycle) * 2.3;
    if (lumen_hash12(key + 1.9) > 0.35 * rain) {
        return vec4(0.0);
    }
    vec2 local = fract(grid) * vec2(1.0, 3.0);
    float lane = 0.3 + 0.4 * lumen_hash12(key + 4.4);
    float start = 2.4 + 0.3 * lumen_hash12(key + 6.1);
    float slide = smoothstep(0.2, 0.95, age);
    float y = start - slide * slide * (start - 0.35);
    float pathX = lane + sin(local.y * 5.0 + seed * 10.0) * 0.06;
    vec2 center = vec2(lane + sin(y * 5.0 + seed * 10.0) * 0.06, y);
    float radius = (0.14 + 0.06 * lumen_hash12(key + 3.7)) * (1.0 - 0.2 * slide);
    vec2 delta = local - center;
    vec2 shaped = delta * vec2(1.0, delta.y > 0.0 ? 0.7 : 1.1);
    float d = length(shaped) / radius;
    float drop = 1.0 - smoothstep(0.3, 1.0, d);
    float fade = smoothstep(0.0, 0.05, age) * (1.0 - smoothstep(0.85, 1.0, age));
    float across = abs(local.x - pathX) / (radius * 0.4);
    float behind = clamp((local.y - y) / max(start - y, 0.001), 0.0, 1.0);
    float isBehind = step(y, local.y) * step(local.y, start);
    float trail = (1.0 - smoothstep(0.1, 1.0, across)) * isBehind * (1.0 - behind * 0.7) * slide;
    vec2 toUv = 1.0 / (density * aspect);
    vec2 offset = delta * toUv * drop * 1.2 + vec2(local.x - pathX, 0.0) * toUv * trail * 0.6;
    float glint = 1.0 - smoothstep(0.0, 0.5, length(shaped / radius - vec2(-0.3, 0.35)));
    float shade = glint * 0.45 * drop - smoothstep(0.4, 1.0, d) * drop * 0.2 - trail * 0.05;
    return vec4(offset, 0.0, shade) * fade;
}

vec4 screenDrops(vec2 uv) {
    float exposed = clamp(float(eyeBrightnessSmooth.y) / 240.0 * 1.5 - 0.5, 0.0, 1.0);
    float weather = rainStrength * exposed * float(dimension == 0);
    float rain = weather * screenRain;
    float snow = weather * screenSnow;
    if (rain + snow <= 0.01) {
        return vec4(0.0);
    }
    vec2 aspect = vec2(viewWidth / viewHeight, 1.0);
    vec4 drops = vec4(0.0);
    for (int layer = 0; layer < 3; layer++) {
        float density = 4.0 + float(layer) * 4.0;
        vec2 grid = uv * aspect * density;
        vec2 cell = floor(grid) + float(layer) * 41.3;
        float seed = lumen_hash12(cell);
        float cycle = frameTimeCounter / (2.5 + seed * 3.0) + seed * 7.0;
        float age = fract(cycle);
        vec2 key = cell + floor(cycle) * 1.7;
        float chance = lumen_hash12(key + 5.3);
        bool isDrop = chance < 0.5 * rain;
        bool isFlake = chance > 1.0 - 0.2 * snow;
        if (!isDrop && !isFlake) {
            continue;
        }
        vec2 center = floor(grid) + 0.25 + 0.5 * vec2(lumen_hash12(key + 2.1), lumen_hash12(key + 9.4));
        vec2 delta = grid - center;
        float size = 1.0 - float(layer) * 0.2;
        if (isDrop) {
            float radius = (0.12 + 0.1 * lumen_hash12(key + 3.7)) * size;
            float d = length(delta) / radius;
            float drop = 1.0 - smoothstep(0.35, 1.0, d);
            float fade = smoothstep(0.0, 0.04, age) * (1.0 - age) * (1.0 - age);
            drops.xy += delta / (density * aspect) * drop * fade * 1.2;
            float glint = 1.0 - smoothstep(0.0, 0.5, length(delta / radius - vec2(-0.3, 0.35)));
            drops.w += (glint * 0.45 * drop - smoothstep(0.4, 1.0, d) * drop * 0.2) * fade;
        } else {
            float radius = (0.08 + 0.04 * lumen_hash12(key + 3.7)) * size;
            float melt = smoothstep(0.15, 0.55, age);
            float flake = pixelSnowflake(delta, radius, melt, lumen_hash12(key + 6.2));
            drops.z += flake * smoothstep(0.0, 0.05, age) * (1.0 - melt);
            float water = 1.0 - smoothstep(0.6, 1.0, length(delta) / (radius * 0.45));
            drops.xy += delta / (density * aspect) * water * melt * (1.0 - age) * 0.8;
        }
    }
    if (rain > 0.01) {
        for (int layer = 0; layer < 2; layer++) {
            drops += slidingDrop(uv, aspect, 5.0 + float(layer) * 3.0, 17.0 + float(layer) * 29.0, rain);
        }
    }
    drops.z = min(drops.z, 1.0) * snow;
    return drops;
}

float screenFrost(vec2 uv) {
    float exposed = clamp(float(eyeBrightnessSmooth.y) / 240.0 * 1.5 - 0.5, 0.0, 1.0);
    float strength = frostBuildup * exposed * float(dimension == 0);
    if (strength <= 0.01) {
        return 0.0;
    }
    vec2 p = uv * vec2(viewWidth / viewHeight, 1.0);
    float crystals = lumen_valueNoise(p * 18.0) * 0.6 + lumen_valueNoise(p * 55.0 + 7.0) * 0.4;
    float edge = length((uv - 0.5) * vec2(1.3, 1.6));
    return smoothstep(0.75, 1.0, edge + crystals * 0.35 + strength * 0.25 - 0.1) * strength;
}

void main() {
    vec2 uv = texcoord;
    float t = frameTimeCounter;
    float heat = 0.0;
    float frost = 0.0;
    float rime = 0.0;
    float dropShade = 0.0;
#ifdef WET_SCREEN
    if (isEyeInWater == 0) {
        if (waterExit > 0.001) {
            uv = 0.5 + (uv - 0.5) * (1.0 - waterExitMask(uv));
        }
        heat = lavaExit;
        uv += vec2(sin(uv.y * 60.0 + t * 8.0), cos(uv.x * 50.0 + t * 7.0)) * 0.004 * heat;
        vec4 drops = screenDrops(uv);
        uv -= drops.xy;
        frost = drops.z * 0.55;
        rime = screenFrost(uv);
        dropShade = drops.w;
    }
#endif
    vec3 scene = texture(sceneTex, uv).rgb;
#if CHROMATIC_ABERRATION > 0
    vec2 fringe = (uv - 0.5) * float(CHROMATIC_ABERRATION) * 0.0025;
    scene.r = texture(sceneTex, uv - fringe).r;
    scene.b = texture(sceneTex, uv + fringe).b;
#endif
    float flakeLight = max(lumen_luminance(scene) * 1.5, 0.08 + 0.4 * lumen_daylight());
    scene = mix(scene, vec3(0.92, 0.96, 1.0) * flakeLight, frost * 0.85);
    scene *= 1.0 + dropShade;
    scene = mix(scene, vec3(0.85, 0.92, 1.0) * max(lumen_luminance(scene) * 1.3, 0.05), rime * 0.45);

    scene = tonemap(scene * EXPOSURE);
    scene = clamp((scene - 0.45) * CONTRAST + 0.45, 0.0, 1.0);
    float gray = (scene.r + scene.g + scene.b) / 3.0;
    float saturation = SATURATION * 1.07;
    scene = scene * saturation - gray * (saturation - 1.0);
    float chroma = max(scene.r, max(scene.g, scene.b)) - min(scene.r, min(scene.g, scene.b));
    scene = max(mix(vec3(lumen_luminance(scene)), scene, 1.0 + (VIBRANCE - 1.0) * (1.0 - chroma)), 0.0);

    vec2 centered = texcoord - 0.5;
    float vignette = dot(centered, centered) * VIGNETTE;
    if (isEyeInWater == 1) {
        scene *= vec3(0.85, 1.0, 1.05);
        vignette *= 2.5;
    }
    scene *= 1.0 - vignette * (1.0 - lumen_luminance(scene));
    scene = mix(scene, scene * vec3(1.25, 0.85, 0.6), heat * 0.6);

    vec3 dither = texelFetch(ditherNoise, ivec2(gl_FragCoord.xy) % textureSize(ditherNoise, 0), 0).rgb - 0.5;
    color = vec4(scene + dither / 255.0, 1.0);
}

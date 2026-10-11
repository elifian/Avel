#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/sky.glsl"

uniform sampler2D colortex0;

in vec2 texcoord;

layout(location = 0) out vec4 color;

vec3 tonemap(vec3 x) {
    const float a = 1.05;
    const float hdrMax = 8.0;
    const float mid = 0.25;
    const float b = (-pow(mid, a) + pow(hdrMax, a) * mid) / ((pow(hdrMax, a) - pow(mid, a)) * mid);
    const float c = (pow(hdrMax, a) * pow(mid, a) - pow(hdrMax, a) * pow(mid, a) * mid) / ((pow(hdrMax, a) - pow(mid, a)) * mid);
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
    return sqrt(min(max(n - (1.0 - sqrt(waterExit)) * 0.7, 0.0) * (1.0 + waterExit), 1.0)) * 0.3 * smoothstep(0.0, 0.35, waterExit);
}

void main() {
    vec2 uv = texcoord;
    float t = frameTimeCounter;
    float heat = 0.0;
#ifdef WET_SCREEN
    if (isEyeInWater == 0) {
        if (waterExit > 0.001) {
            uv = 0.5 + (uv - 0.5) * (1.0 - waterExitMask(uv));
        }
        heat = lavaExit;
        uv += vec2(sin(uv.y * 60.0 + t * 8.0), cos(uv.x * 50.0 + t * 7.0)) * 0.004 * heat;
    }
#endif
    vec3 scene = texture(colortex0, uv).rgb;
#if CHROMATIC_ABERRATION > 0
    vec2 fringe = (uv - 0.5) * float(CHROMATIC_ABERRATION) * 0.0025;
    scene.r = texture(colortex0, uv - fringe).r;
    scene.b = texture(colortex0, uv + fringe).b;
#endif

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

    color = vec4(scene, 1.0);
}

#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/sky.glsl"
#include "/lumen/shadow.glsl"

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform sampler2DShadow shadowtex0;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

#if GODRAY_QUALITY == 1
const int RAY_STEPS = 6;
const int WATER_RAY_STEPS = 8;
#elif GODRAY_QUALITY == 2
const int RAY_STEPS = 12;
const int WATER_RAY_STEPS = 16;
#else
const int RAY_STEPS = 20;
const int WATER_RAY_STEPS = 24;
#endif
const float WATER_RAY_RANGE = 40.0;

float ditherNoise() {
    return fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
}

vec3 volumetricLight() {
#ifdef SHADOWS
    float sky = clamp(float(eyeBrightnessSmooth.y) / 240.0, 0.0, 1.0);
    if (sky <= 0.0) {
        return vec3(0.0);
    }
    float depth = texture(depthtex0, texcoord).r;
    vec4 view = gbufferProjectionInverse * vec4(vec3(texcoord, depth) * 2.0 - 1.0, 1.0);
    vec3 feet = mat3(gbufferModelViewInverse) * (view.xyz / view.w);
    float distance = length(feet);
    float range = min(distance, shadowDistance * 0.9);
    vec3 direction = feet / distance;
    vec3 lightDir = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
    float density = 0.003 * (1.0 + biomeHumid * 0.8 + rainStrength * 2.0);
    float stepLength = range / float(RAY_STEPS);
    float t = stepLength * ditherNoise();
    mat4 shadowMatrix = shadowProjection * shadowModelView;
    vec3 shadowOrigin = (shadowMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    vec3 shadowStep = mat3(shadowMatrix) * direction;
    float light = 0.0;
    for (int i = 0; i < RAY_STEPS; i++) {
        vec3 coord = lumen_distortShadow(shadowOrigin + shadowStep * t, SHADOW_DISTORTION) * 0.5 + 0.5;
        float visible = texture(shadowtex0, vec3(coord.xy, coord.z - 0.0005));
        light += visible * exp(-t * density);
        t += stepLength;
    }
    light *= stepLength * density;
    float cosTheta = dot(direction, lightDir);
    float phase = 0.25 + mix(0.8, 2.0, lumen_sunsetAmount()) * pow(max(cosTheta, 0.0), 8.0);
    float timeOfDay = mix(0.25 * GODRAY_NIGHT, mix(0.015 * GODRAY_NOON, 0.3 * GODRAY_SUNSET, lumen_sunsetAmount()), lumen_daylight());
    return lightColor() * light * phase * timeOfDay * sky * GODRAY_STRENGTH * (1.0 - lumen_caveFactor());
#else
    return vec3(0.0);
#endif
}

vec3 waterRays() {
#ifdef SHADOWS
    float depth = texture(depthtex0, texcoord).r;
    vec4 view = gbufferProjectionInverse * vec4(vec3(texcoord, depth) * 2.0 - 1.0, 1.0);
    vec3 feet = mat3(gbufferModelViewInverse) * (view.xyz / view.w);
    float range = min(length(feet), WATER_RAY_RANGE);
    vec3 direction = normalize(feet);
    vec3 lightDir = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
    float stepLength = range / float(WATER_RAY_STEPS);
    float t = stepLength * ditherNoise();
    float time = frameTimeCounter * 0.6;
    float light = 0.0;
    for (int i = 0; i < WATER_RAY_STEPS; i++) {
        vec3 sample = direction * t;
        vec4 shadowClip = shadowProjection * (shadowModelView * vec4(sample, 1.0));
        vec3 coord = lumen_distortShadow(shadowClip.xyz, SHADOW_DISTORTION) * 0.5 + 0.5;
        float visible = texture(shadowtex0, vec3(coord.xy, coord.z - 0.0005));
        vec2 shaft = (sample.xz + cameraPosition.xz) * 0.35 - lightDir.xz * (sample.y + cameraPosition.y) * 0.35;
        float flicker = 0.55 + 0.9 * lumen_valueNoise(shaft + vec2(time, time * 0.7));
        light += visible * flicker * exp(-t * 0.09);
        t += stepLength;
    }
    light *= stepLength / WATER_RAY_RANGE;
    float phase = 0.35 + 0.65 * pow(max(dot(direction, lightDir), 0.0), 3.0);
    float sky = clamp(float(eyeBrightnessSmooth.y) / 240.0, 0.0, 1.0);
    return lightColor() * vec3(0.12, 0.5, 0.62) * light * phase * sky * GODRAY_STRENGTH * 1.6;
#else
    return vec3(0.0);
#endif
}

void main() {
    color = texture(colortex0, texcoord);
#ifdef GODRAYS
    if (dimension != 0 || isEyeInWater >= 2) {
        return;
    }
    color.rgb += isEyeInWater == 1 ? waterRays() : volumetricLight();
#endif
}

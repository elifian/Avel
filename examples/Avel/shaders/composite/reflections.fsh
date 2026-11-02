#version 450 core

#include "/lib/sky.glsl"

uniform sampler2D depthtex0;
uniform sampler2D depthtex1;

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;
layout(location = 1) out vec4 reflectionHistory;

const int SSR_STEPS = 24;
const int SSR_REFINE_STEPS = 5;

float traceScreen(vec3 origin, vec3 direction, out vec2 hitUv) {
    float stepLength = 0.6;
    vec3 position = origin;
    for (int i = 0; i < SSR_STEPS; i++) {
        vec3 previous = position;
        position += direction * stepLength;
        vec3 screen = avel_toScreen(position);
        if (any(lessThan(screen.xy, vec2(0.0))) || any(greaterThan(screen.xy, vec2(1.0))) || position.z > -0.05) {
            return 0.0;
        }
        float sceneDepth = texture(depthtex1, screen.xy).r;
        if (sceneDepth < 1.0 && screen.z > sceneDepth) {
            float sceneDistance = -avel_toView(screen.xy, sceneDepth).z;
            float tolerance = stepLength * 2.5 + 0.5;
            float behind = -position.z - sceneDistance;
            if (behind < tolerance) {
                vec3 low = previous;
                vec3 high = position;
                for (int j = 0; j < SSR_REFINE_STEPS; j++) {
                    vec3 middle = (low + high) * 0.5;
                    vec3 middleScreen = avel_toScreen(middle);
                    if (middleScreen.z > texture(depthtex1, middleScreen.xy).r) {
                        high = middle;
                    } else {
                        low = middle;
                    }
                }
                hitUv = avel_toScreen(high).xy;
                return 1.0 - smoothstep(tolerance * 0.5, tolerance, behind);
            }
        }
        stepLength *= 1.3;
    }
    return 0.0;
}

float traceHit(vec3 viewPosition, vec3 normal, vec3 reflected, out vec3 hit) {
    vec2 hitUv;
    float confidence = traceScreen(viewPosition + normal * 0.02, reflected, hitUv);
    if (confidence <= 0.0) {
        return 0.0;
    }
    vec2 edge = smoothstep(0.0, 0.12, hitUv) * smoothstep(0.0, 0.12, 1.0 - hitUv);
    confidence *= edge.x * edge.y * (1.0 - smoothstep(0.0, 0.4, reflected.z));
    float hitDepth = texture(depthtex1, hitUv).r;
    vec3 hitNormal = avel_decodeNormal(texture(normalTex, hitUv));
    vec3 hitView = avel_toView(hitUv, hitDepth);
    vec3 snapped = avel_toScreen((gbufferModelView * vec4(avel_pixelSnap(avel_toWorld(hitView),
            hitNormal) - cameraPosition, 1.0)).xyz);
    float snappedDistance = -avel_toView(snapped.xy, texture(depthtex1, snapped.xy).r).z;
    vec2 sampleUv = abs(snappedDistance + hitView.z) < 0.1 - hitView.z * 0.01 ? snapped.xy : hitUv;
    hit = textureLod(sceneTex, sampleUv, 0.0).rgb;
    return confidence;
}

vec3 reflectionCorrection(vec3 world, vec3 worldNormal, float gloss) {
    vec3 viewPosition = (gbufferModelView * vec4(world - cameraPosition, 1.0)).xyz;
    vec3 normal = normalize(mat3(gbufferModelView) * worldNormal);
    vec3 viewDir = normalize(viewPosition);
    vec3 reflected = reflect(viewDir, normal);
    vec3 hit = vec3(0.0);
    float confidence = traceHit(viewPosition, normal, reflected, hit);
    float facing = max(dot(-viewDir, normal), 0.0);
    if (gloss > 0.0) {
        vec3 reflection = mix(endSky(mat3(gbufferModelViewInverse) * reflected), hit, confidence);
        float fresnel = 0.15 + 0.85 * pow(1.0 - facing, 5.0);
        return (reflection - color.rgb) * gloss * fresnel * REFLECTION_STRENGTH;
    }
    if (confidence <= 0.0) {
        return vec3(0.0);
    }
    float skyLight = clamp((texture(surfaceTex, texcoord).g - 1.0 / 32.0) * 16.0 / 15.0, 0.0, 1.0);
    vec3 skyReflection = dimension == 0 ? skyRadiance(reflected) * WATER_SKY_REFLECTION * skyLight * skyLight
            : avel_toLinear(fogColor) * 0.3;
    float fresnel = avel_waterFresnel(facing);
    return (hit - skyReflection) * texture(waterTex, texcoord).rgb * fresnel * confidence * 0.85 * REFLECTION_STRENGTH;
}

vec3 accumulate(vec3 current, vec3 world) {
    vec3 previousView = (gbufferPreviousModelView * vec4(world - previousCameraPosition, 1.0)).xyz;
    vec4 previousClip = gbufferPreviousProjection * vec4(previousView, 1.0);
    vec2 previousUv = previousClip.xy / previousClip.w * 0.5 + 0.5;
    current = clamp(current, vec3(-16.0), vec3(16.0));
    float distance = length(world - cameraPosition);
    reflectionHistory = vec4(current, distance);
    if (any(lessThan(previousUv, vec2(0.0))) || any(greaterThan(previousUv, vec2(1.0)))) {
        return current;
    }
    vec4 history = texelFetch(historyTex, ivec2(previousUv * vec2(viewWidth, viewHeight)), 0);
    if (any(isnan(history)) || any(isinf(history)) || abs(history.a - length(previousView)) > 0.05 * history.a + 0.1) {
        return current;
    }
    float motion = length((previousUv - texcoord) * vec2(viewWidth, viewHeight));
    vec3 blended = mix(history.rgb, current, mix(0.1, 0.25, smoothstep(0.0, 8.0, motion)));
    reflectionHistory.rgb = blended;
    return blended;
}

void main() {
    reflectionHistory = vec4(0.0);
    color = texture(sceneTex, texcoord);
    float waterAlpha = texture(waterTex, texcoord).a;
    vec4 surface = texture(surfaceTex, texcoord);
    float gloss = waterAlpha <= 0.0 && avel_decodeMaterial(surface) == MATERIAL_END_STONE ? surface.a : 0.0;
    float depth = texture(depthtex0, texcoord).r;
    if (waterAlpha <= 0.0 && gloss <= 0.0 || depth < 0.56 || isEyeInWater != 0) {
        return;
    }
    vec3 worldNormal = avel_decodeNormal(texture(normalTex, texcoord));
    vec3 world = avel_pixelSnap(avel_toWorld(avel_toView(texcoord, depth)), worldNormal);
    vec3 correction = accumulate(reflectionCorrection(world, worldNormal, gloss), world);
    color.rgb = max(color.rgb + correction * (gloss > 0.0 ? 1.0 : waterAlpha), vec3(0.0));
}

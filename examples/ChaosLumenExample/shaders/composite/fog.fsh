#version 330 compatibility

#include "/lib/settings.glsl"
#include "/lib/clouds.glsl"

/*
const int colortex0Format = RGBA16F;
const int colortex1Format = RGBA16;
const int colortex2Format = RGBA8;
const int colortex3Format = RGBA16F;
const bool colortex0MipmapEnabled = true;
*/

uniform sampler2D colortex0;
uniform sampler2D depthtex0;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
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
    vec3 scene = texture(colortex0, uv).rgb;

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
        vec3 fog = lumen_toLinear(fogColor) * 0.6;
        scene = isSky ? fog : mix(scene, fog, clamp(1.0 - exp(-distance * 0.012 * FOG_DENSITY) + smoothstep(fogEnd * 0.6, fogEnd, distance), 0.0, 1.0));
    } else if (dimension == 1) {
        if (!isSky) {
            scene = mix(scene, vec3(0.03, 0.015, 0.05), clamp(1.0 - exp(-distance * 0.006 * FOG_DENSITY) + smoothstep(fogEnd * 0.7, fogEnd, distance), 0.0, 1.0));
        }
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

    float dark = max(blindness, darknessFactor);
    if (dark > 0.0) {
        scene *= 1.0 - clamp((distance - 2.0) / 6.0, 0.0, 1.0) * dark;
    }
    color = vec4(scene, 1.0);
}

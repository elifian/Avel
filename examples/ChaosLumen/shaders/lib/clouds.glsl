#ifndef LIB_CLOUDS
#define LIB_CLOUDS

#include "/lib/sky.glsl"

const float CLOUD_BOTTOM = float(CLOUD_HEIGHT);
const float CLOUD_TOP = CLOUD_BOTTOM + 10.0;
const float CLOUD_CELL = 12.0;
const float CLOUD_RANGE = float(CLOUD_DISTANCE);
const float CLOUD_OPAQUE_PATH = 2.5;
const int CLOUD_STEPS = 96 * CLOUD_DISTANCE / 1100;
const int CLOUD_MAP_SIZE = 512;

const float CLOUD_FACE_TOP = 1.0;
const float CLOUD_FACE_SIDE_X = 0.86;
const float CLOUD_FACE_SIDE_Z = 0.8;
const float CLOUD_FACE_BOTTOM = 0.72;

vec3 cloudOrigin() {
    return cameraPosition + vec3(frameTimeCounter * 0.6 * CLOUD_SPEED, 0.0, 0.0);
}

bool cloudShape(vec2 cell, float aurora) {
    float shape = lumen_valueNoise(cell * 0.19) * 0.65 + lumen_valueNoise(cell * 0.47 + 19.0) * 0.35;
    return shape > 0.6 - rainStrength * 0.12 + aurora * 0.08 - (CLOUD_COVERAGE - 1.0) * 0.12;
}

#ifndef CLOUD_MAP_WRITER
bool cloudCell(vec2 cell) {
    return texelFetch(cloudMap, ivec2(mod(cell, float(CLOUD_MAP_SIZE))), 0).r > 0.5;
}

vec3 cloudLight(float face, float day, float towardSun, float height, float aurora) {
    vec3 ambient = mix(vec3(0.008, 0.01, 0.017), vec3(0.78, 0.84, 0.95), day);
    ambient = mix(ambient, vec3(0.72, 0.52, 0.46), lumen_sunsetAmount() * 0.5);
    float lit = height * height * (0.55 + 0.45 * face);
    vec3 color = ambient * mix(0.5, 1.0, height) * face + lightColor() * lit * mix(0.05, 0.22, day);
    color += lightColor() * pow(towardSun, 3.0) * lumen_sunsetAmount() * 0.45;
    color += auroraColor() * aurora * (1.0 - height * 0.5) * 0.035 * AURORA_BRIGHTNESS;
    return mix(color, vec3(lumen_luminance(color)) * 0.75, rainStrength * 0.6) * CLOUD_BRIGHTNESS;
}

vec4 traceClouds(vec3 worldDir, float maxDistance, out float hitDistance) {
    hitDistance = maxDistance;
    if (abs(worldDir.y) < 0.0001) {
        return vec4(0.0);
    }
    vec3 origin = cloudOrigin();
    float aurora = auroraAmount();
    float cloudTop = mix(CLOUD_TOP, CLOUD_BOTTOM + 6.0, aurora);
    float enter = (CLOUD_BOTTOM - origin.y) / worldDir.y;
    float leave = (cloudTop - origin.y) / worldDir.y;
    if (enter > leave) {
        float swap = enter;
        enter = leave;
        leave = swap;
    }
    float t = max(enter, 0.0);
    leave = min(leave, min(maxDistance, CLOUD_RANGE));
    if (t >= leave) {
        return vec4(0.0);
    }

    vec2 dir = worldDir.xz;
    vec2 cell = floor((origin.xz + dir * t) / CLOUD_CELL);
    vec2 stepDir = sign(dir);
    vec2 inverse = 1.0 / max(abs(dir), vec2(1e-5));
    float day = lumen_daylight();
    float towardSun = max(dot(worldDir, normalize(mat3(gbufferModelViewInverse) * sunPosition)), 0.0);
    vec3 color = vec3(0.0);
    float transmittance = 1.0;
    float face = enter > 0.0 ? (worldDir.y < 0.0 ? CLOUD_FACE_TOP : CLOUD_FACE_BOTTOM) : CLOUD_FACE_SIDE_X;
    for (int i = 0; i < CLOUD_STEPS && t < leave && transmittance > 0.03; i++) {
        vec2 boundary = (cell + max(stepDir, 0.0)) * CLOUD_CELL;
        vec2 exits = abs(boundary - origin.xz) * inverse;
        exits = mix(exits, vec2(1e9), equal(dir, vec2(0.0)));
        exits = max(exits, vec2(t));
        float next = min(min(exits.x, exits.y), leave);
        bool isCloud = cloudCell(cell);
        if (isCloud) {
            vec2 middle = origin.xz + dir * (t + next) * 0.5;
            float density = lumen_valueNoise(middle * 0.045) * 0.65 + lumen_valueNoise(middle * 0.13 + 7.0) * 0.35;
            density = mix(1.0, density * 1.6, 0.3 + 0.5 * aurora);
            float alpha = 1.0 - exp(-(next - t) / CLOUD_OPAQUE_PATH * mix(1.6, 0.55, aurora) * density);
            if (transmittance == 1.0) {
                hitDistance = t;
            }
            color += transmittance * alpha * cloudLight(face, day, towardSun,
                    clamp((origin.y + worldDir.y * (hitDistance + CLOUD_OPAQUE_PATH * 0.5) - CLOUD_BOTTOM) / (cloudTop
                    - CLOUD_BOTTOM), 0.0, 1.0), aurora);
            transmittance *= 1.0 - alpha;
        }
        if (exits.x < exits.y) {
            cell.x += stepDir.x;
            face = isCloud ? face : CLOUD_FACE_SIDE_X;
        } else {
            cell.y += stepDir.y;
            face = isCloud ? face : CLOUD_FACE_SIDE_Z;
        }
        t = next;
    }
    float coverage = 1.0 - transmittance;
    if (coverage <= 0.0) {
        return vec4(0.0);
    }
    float fade = 1.0 - smoothstep(CLOUD_RANGE * 0.55, CLOUD_RANGE, hitDistance);
    return vec4(color / coverage, coverage * fade);
}
#endif

#endif

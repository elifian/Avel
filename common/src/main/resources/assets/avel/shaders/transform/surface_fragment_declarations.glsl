struct AvelSurface {
    vec4 albedo;
    vec3 normal;
    vec4 specular;
    float emission;
    int materialId;
    vec2 lightmap;
    vec4 baseColor;
    vec3 position;
};

uniform sampler2D avel_surfaceTexture;

#ifndef AVEL_ALBEDO_LOD_BIAS
#define AVEL_ALBEDO_LOD_BIAS 0.0
#endif

in vec2 avel_surfaceUv;
in vec4 avel_surfaceTint;
in vec2 avel_surfaceLightmap;
in vec3 avel_surfacePosition;
in vec3 avel_surfaceNormal;
flat in int avel_surfaceMaterialId;

const float AVEL_SURFACE_ID_SCALE = 255.0;
const float AVEL_SURFACE_EMISSIVE_BRIGHTNESS = 2.0;
const float AVEL_SURFACE_MIN_LENGTH = 1.0e-6;

int avel_surfaceDefaultMaterialId() {
    if (avel_surfaceMaterialId > 0) {
        return avel_surfaceMaterialId;
    }
    if (currentRenderedItemId > 0) {
        return currentRenderedItemId;
    }
    if (entityId > 0) {
        return entityId;
    }
    return blockEntityId;
}

vec3 avel_surfaceSafeNormalize(vec3 vector) {
    float vectorLength = length(vector);
    return vectorLength > AVEL_SURFACE_MIN_LENGTH ? vector / vectorLength : vec3(0.0, 1.0, 0.0);
}

int avel_surfaceDecodeRawId(float stored) {
    return int(round(stored));
}

float avel_surfaceEncodeRawId(int id) {
    return float(id);
}

int avel_surfaceDecodeUnorm8Id(float stored) {
    return int(round(stored * AVEL_SURFACE_ID_SCALE));
}

float avel_surfaceEncodeUnorm8Id(int id) {
    return float(clamp(id, 0, int(AVEL_SURFACE_ID_SCALE))) / AVEL_SURFACE_ID_SCALE;
}

vec3 avel_surfaceDecodeSigned(vec3 stored) {
    return stored * 2.0 - 1.0;
}

vec3 avel_surfaceEncodeSigned(vec3 normal) {
    return normal * 0.5 + 0.5;
}

vec2 avel_surfaceSignNotZero(vec2 value) {
    return vec2(value.x >= 0.0 ? 1.0 : -1.0, value.y >= 0.0 ? 1.0 : -1.0);
}

vec3 avel_surfaceDecodeOctahedral(vec2 stored) {
    vec3 normal = vec3(stored, 1.0 - abs(stored.x) - abs(stored.y));
    if (normal.z < 0.0) {
        normal.xy = (1.0 - abs(normal.yx)) * avel_surfaceSignNotZero(normal.xy);
    }
    return avel_surfaceSafeNormalize(normal);
}

vec2 avel_surfaceEncodeOctahedral(vec3 normal) {
    vec2 folded = normal.xy / (abs(normal.x) + abs(normal.y) + abs(normal.z));
    return normal.z >= 0.0 ? folded : (1.0 - abs(folded.yx)) * avel_surfaceSignNotZero(folded);
}

vec3 avel_surfaceDecodeSpheremap(vec2 stored) {
    vec2 scaled = stored * 4.0 - 2.0;
    float squaredLength = dot(scaled, scaled);
    float factor = sqrt(max(1.0 - squaredLength / 4.0, 0.0));
    return avel_surfaceSafeNormalize(vec3(scaled * factor, 1.0 - squaredLength / 2.0));
}

vec2 avel_surfaceEncodeSpheremap(vec3 normal) {
    float factor = sqrt(max(8.0 * normal.z + 8.0, AVEL_SURFACE_MIN_LENGTH));
    return normal.xy / factor + 0.5;
}

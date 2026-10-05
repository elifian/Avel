struct LumenSurface {
    vec4 albedo;
    vec3 normal;
    vec4 specular;
    float emission;
    int materialId;
    vec2 lightmap;
    vec4 baseColor;
    vec3 position;
};

uniform sampler2D lumen_surfaceTexture;

#ifndef LUMEN_ALBEDO_LOD_BIAS
#define LUMEN_ALBEDO_LOD_BIAS 0.0
#endif

in vec2 lumen_surfaceUv;
in vec4 lumen_surfaceTint;
in vec2 lumen_surfaceLightmap;
in vec3 lumen_surfacePosition;
in vec3 lumen_surfaceNormal;
flat in int lumen_surfaceMaterialId;

const float LUMEN_SURFACE_ID_SCALE = 255.0;
const float LUMEN_SURFACE_EMISSIVE_BRIGHTNESS = 2.0;
const float LUMEN_SURFACE_MIN_LENGTH = 1.0e-6;

int lumen_surfaceDefaultMaterialId() {
    if (lumen_surfaceMaterialId > 0) {
        return lumen_surfaceMaterialId;
    }
    if (currentRenderedItemId > 0) {
        return currentRenderedItemId;
    }
    if (entityId > 0) {
        return entityId;
    }
    return blockEntityId;
}

vec3 lumen_surfaceSafeNormalize(vec3 vector) {
    float vectorLength = length(vector);
    return vectorLength > LUMEN_SURFACE_MIN_LENGTH ? vector / vectorLength : vec3(0.0, 1.0, 0.0);
}

int lumen_surfaceDecodeRawId(float stored) {
    return int(round(stored));
}

float lumen_surfaceEncodeRawId(int id) {
    return float(id);
}

int lumen_surfaceDecodeUnorm8Id(float stored) {
    return int(round(stored * LUMEN_SURFACE_ID_SCALE));
}

float lumen_surfaceEncodeUnorm8Id(int id) {
    return float(clamp(id, 0, int(LUMEN_SURFACE_ID_SCALE))) / LUMEN_SURFACE_ID_SCALE;
}

vec3 lumen_surfaceDecodeSigned(vec3 stored) {
    return stored * 2.0 - 1.0;
}

vec3 lumen_surfaceEncodeSigned(vec3 normal) {
    return normal * 0.5 + 0.5;
}

vec2 lumen_surfaceSignNotZero(vec2 value) {
    return vec2(value.x >= 0.0 ? 1.0 : -1.0, value.y >= 0.0 ? 1.0 : -1.0);
}

vec3 lumen_surfaceDecodeOctahedral(vec2 stored) {
    vec3 normal = vec3(stored, 1.0 - abs(stored.x) - abs(stored.y));
    if (normal.z < 0.0) {
        normal.xy = (1.0 - abs(normal.yx)) * lumen_surfaceSignNotZero(normal.xy);
    }
    return lumen_surfaceSafeNormalize(normal);
}

vec2 lumen_surfaceEncodeOctahedral(vec3 normal) {
    vec2 folded = normal.xy / (abs(normal.x) + abs(normal.y) + abs(normal.z));
    return normal.z >= 0.0 ? folded : (1.0 - abs(folded.yx)) * lumen_surfaceSignNotZero(folded);
}

vec3 lumen_surfaceDecodeSpheremap(vec2 stored) {
    vec2 scaled = stored * 4.0 - 2.0;
    float squaredLength = dot(scaled, scaled);
    float factor = sqrt(max(1.0 - squaredLength / 4.0, 0.0));
    return lumen_surfaceSafeNormalize(vec3(scaled * factor, 1.0 - squaredLength / 2.0));
}

vec2 lumen_surfaceEncodeSpheremap(vec3 normal) {
    float factor = sqrt(max(8.0 * normal.z + 8.0, LUMEN_SURFACE_MIN_LENGTH));
    return normal.xy / factor + 0.5;
}

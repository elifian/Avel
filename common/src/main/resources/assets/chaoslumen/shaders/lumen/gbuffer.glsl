#ifndef LUMEN_GBUFFER
#define LUMEN_GBUFFER

vec4 lumen_encodeNormal(vec3 worldNormal) {
    return vec4(worldNormal * 0.5 + 0.5, 1.0);
}

vec3 lumen_decodeNormal(vec4 normalData) {
    return normalize(normalData.xyz * 2.0 - 1.0);
}

vec4 lumen_encodeSurface(vec2 lightmap, int materialId) {
    return vec4(lightmap, float(materialId) / 255.0, 1.0);
}

vec2 lumen_decodeLightmap(vec4 surfaceData) {
    return surfaceData.rg;
}

int lumen_decodeMaterial(vec4 surfaceData) {
    return int(surfaceData.b * 255.0 + 0.5);
}

#endif

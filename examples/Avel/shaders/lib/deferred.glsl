#ifndef LIB_DEFERRED
#define LIB_DEFERRED

#include "/lib/common.glsl"

vec4 encodeUnlitNormal(vec3 worldNormal, float ao) {
    return vec4(worldNormal * 0.5 + 0.5, 0.25 + ao * 0.5);
}

bool isUnlit(vec4 normalData) {
    return abs(normalData.a - 0.5) < 0.375;
}

float unlitAo(vec4 normalData) {
    return (normalData.a - 0.25) * 2.0;
}

#endif

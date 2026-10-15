#ifndef LIB_WAVING
#define LIB_WAVING

#include "/lib/common.glsl"
#include "/lumen/waving.glsl"

int materialOf(int id) {
    if (id == 10002) return MATERIAL_PLANT;
    if (id == 10003) return MATERIAL_LEAVES;
    if (id == 10004) return MATERIAL_LAVA;
    if (id == 10005) return MATERIAL_EMISSIVE;
    if (id == 10006) return MATERIAL_END_STONE;
    return MATERIAL_SOLID;
}

vec3 waveOffset(vec3 world, int material, bool isTop, float skyLight) {
#ifdef WAVING_LEAVES
    float amount = material == MATERIAL_LEAVES ? 0.45 : (material == MATERIAL_PLANT && isTop ? 1.0 : 0.0);
#else
    float amount = material == MATERIAL_PLANT && isTop ? 1.0 : 0.0;
#endif
    amount *= smoothstep(0.5, 0.9, skyLight);
    if (amount == 0.0) {
        return vec3(0.0);
    }
#ifdef WAVING_RAIN
    float rain = rainStrength * 0.07;
#else
    float rain = 0.0;
#endif
    return lumen_waveOffset(world, frameTimeCounter * WAVING_SPEED) * (0.05 + rain) * amount * WAVING_STRENGTH;
}

#endif

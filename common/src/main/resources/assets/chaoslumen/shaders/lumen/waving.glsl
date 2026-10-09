#ifndef LUMEN_WAVING
#define LUMEN_WAVING

vec3 lumen_waveOffset(vec3 world, float time) {
    float gust = 0.55 + 0.45 * sin(time * 0.4 + world.x * 0.05 + world.z * 0.04);
    vec3 offset;
    offset.x = sin(time * 1.9 + world.x * 0.8 + world.z * 0.35) + 0.4 * sin(time * 3.7 + world.z * 1.4);
    offset.z = sin(time * 1.5 + world.z * 0.7 + world.x * 0.45) + 0.4 * cos(time * 3.1 + world.x * 1.2);
    offset.y = 0.2 * sin(time * 2.3 + world.x + world.z);
    return offset * gust;
}

#endif

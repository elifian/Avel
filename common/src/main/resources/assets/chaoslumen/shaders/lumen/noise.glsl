#ifndef LUMEN_NOISE
#define LUMEN_NOISE

float lumen_hash12(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float lumen_valueNoise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = lumen_hash12(cell);
    float b = lumen_hash12(cell + vec2(1.0, 0.0));
    float c = lumen_hash12(cell + vec2(0.0, 1.0));
    float d = lumen_hash12(cell + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

#endif

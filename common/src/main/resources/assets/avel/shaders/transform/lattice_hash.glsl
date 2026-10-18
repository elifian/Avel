uint avel_mixBits(uint h) {
    h ^= h >> 16;
    h *= 0x7feb352du;
    h ^= h >> 15;
    h *= 0x846ca68bu;
    h ^= h >> 16;
    return h;
}

float avel_hash(float p) {
    return float(avel_mixBits(floatBitsToUint(p)) >> 8) * (1.0 / 16777216.0);
}

float avel_hash(vec2 p) {
    uint h = avel_mixBits(floatBitsToUint(p.x));
    return float(avel_mixBits(h ^ floatBitsToUint(p.y)) >> 8) * (1.0 / 16777216.0);
}

float avel_hash(vec3 p) {
    uint h = avel_mixBits(floatBitsToUint(p.x));
    h = avel_mixBits(h ^ floatBitsToUint(p.y));
    return float(avel_mixBits(h ^ floatBitsToUint(p.z)) >> 8) * (1.0 / 16777216.0);
}

float avel_hash(vec4 p) {
    uint h = avel_mixBits(floatBitsToUint(p.x));
    h = avel_mixBits(h ^ floatBitsToUint(p.y));
    h = avel_mixBits(h ^ floatBitsToUint(p.z));
    return float(avel_mixBits(h ^ floatBitsToUint(p.w)) >> 8) * (1.0 / 16777216.0);
}

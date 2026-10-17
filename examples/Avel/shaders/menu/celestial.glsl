const float CELESTIAL_TEXELS = 32.0;

ivec2 celestialTexel(vec2 point, vec2 center, float size) {
    return ivec2(floor((point - center) / size * CELESTIAL_TEXELS));
}

float celestialRing(ivec2 texel) {
    return float(max(abs(texel.x + 1 - int(texel.x < 0)), abs(texel.y + 1 - int(texel.y < 0))));
}

float halo(vec2 point, vec2 center, float size) {
    float toward = clamp(1.0 - distance(point, center) / (size * 4.0), 0.0, 1.0);
    return 0.075 / (1.0 - 0.925 * toward * toward * toward) - 0.075;
}

vec4 sunTexel(vec2 point, vec2 center, float size, vec3 tint) {
    float ring = celestialRing(celestialTexel(point, center, size));
    vec3 texel = ring < 6.0 ? vec3(1.0, 1.0, 0.92) : ring < 8.0 ? vec3(1.0, 0.94, 0.55) : vec3(1.0, 0.86, 0.4);
    float alpha = ring < 8.0 ? 1.0 : ring < 10.0 ? 0.45 : 0.0;
    return vec4(texel * tint, alpha);
}

const vec3 CRATERS[5] = vec3[](vec3(-2.5, 2.5, 2.2), vec3(3.0, -2.0, 1.7), vec3(2.5, 4.0, 1.1),
        vec3(-3.0, -3.5, 1.4), vec3(4.5, 1.5, 0.9));

vec4 moonTexel(vec2 point, vec2 center, float size) {
    vec2 cell = vec2(celestialTexel(point, center, size)) + 0.5;
    vec2 extent = abs(cell);
    if (max(extent.x, extent.y) > 8.0) {
        return vec4(0.0);
    }
    float grey = 0.86;
    for (int i = 0; i < 5; i++) {
        float crater = distance(cell, CRATERS[i].xy);
        if (crater < CRATERS[i].z) {
            grey = crater > CRATERS[i].z - 1.0 && cell.y > CRATERS[i].y ? 0.6 : 0.7;
        }
    }
    bool edge = max(extent.x, extent.y) > 7.0;
    if (edge) {
        grey *= cell.x + cell.y < 0.0 ? 0.82 : 1.05;
    }
    return vec4(vec3(0.85, 0.92, 1.1) * grey, 1.0);
}

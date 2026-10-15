#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_VIGNETTE;
uniform float menuOption_CHROMATIC_ABERRATION;
uniform float menuOption_BLOOM;
uniform float menuOption_BLOOM_STRENGTH;
uniform float menuOption_UNDERWATER_DISTORTION;
uniform float menuOption_WET_SCREEN;

const int MARGIN = 6;
const int BRACKET = 12;
const int BLOOM_REACH = 4;
const int DROPS = 7;
const float DROP_TICKS = 160.0;
const vec4 WATER = vec4(0.2, 0.45, 0.8, 0.3);

ivec2 recordLight(ivec2 size) {
    return ivec2(size.x - MARGIN - 6, size.y - MARGIN - 6);
}

bool recording(ivec2 texel, ivec2 size) {
    ivec2 record = texel - recordLight(size);
    return all(greaterThanEqual(record, ivec2(0))) && all(lessThan(record, ivec2(3))) && mod(ticks(), 20.0) < 12.0;
}

vec4 viewfinder(ivec2 texel, ivec2 size) {
    ivec2 inner = texel - ivec2(MARGIN);
    ivec2 span = size - ivec2(2 * MARGIN) - ivec2(1);
    ivec2 edge = min(inner, span - inner);
    if (all(greaterThanEqual(edge, ivec2(0))) && edge.x < BRACKET && edge.y < BRACKET && min(edge.x, edge.y) == 0) {
        return vec4(1.0);
    }
    if (recording(texel, size)) {
        return vec4(1.0, 0.2, 0.2, 1.0);
    }
    ivec2 focus = abs(texel - size / 2);
    if (max(focus.x, focus.y) == 9 && min(focus.x, focus.y) > 5) {
        return vec4(1.0);
    }
    ivec2 thirds = size / 3;
    bool grid = texel.x == thirds.x || texel.x == thirds.x * 2 || texel.y == thirds.y || texel.y == thirds.y * 2;
    return grid && ((texel.x + texel.y) & 3) == 0 ? vec4(vec3(1.0), 0.25) : vec4(0.0);
}

vec4 droplet(ivec2 texel, ivec2 size) {
    for (int i = 0; i < DROPS; i++) {
        float seed = float(i);
        float age = mod(ticks() + hash(vec2(seed, 1.0)) * DROP_TICKS, DROP_TICKS);
        float slide = floor(max(age - 60.0, 0.0) * 0.15);
        float cycle = floor((ticks() + hash(vec2(seed, 1.0)) * DROP_TICKS) / DROP_TICKS);
        vec2 spot = vec2(hash(vec2(seed, cycle)), hash(vec2(cycle, seed + 9.0)));
        ivec2 start = ivec2(floor(spot * vec2(size - 12) + 6.0));
        ivec2 local = texel - start + ivec2(0, int(slide));
        if (local.x < 0 || local.x > 1 || local.y < 0 || local.y > 2 || (local.y == 2 && local.x == 1)) {
            continue;
        }
        bool highlight = local.y == 2 || (local.x == 0 && local.y == 1);
        return highlight ? vec4(0.9, 0.95, 1.0, 0.85) : vec4(0.55, 0.75, 1.0, 0.55);
    }
    return vec4(0.0);
}

void main() {
    ivec2 texel = menuTexel();
    ivec2 size = ivec2(floor(MENU_TEXELS * menuResolution.x / menuResolution.y), int(MENU_TEXELS));
    if (menuOption_WET_SCREEN > 0.5) {
        vec4 drop = droplet(texel, size);
        if (drop.a > 0.0) {
            color = drop;
            return;
        }
    }
    int waterLine = size.y / 4;
    bool underwater = texel.y < waterLine;
    ivec2 lookup = texel;
    if (underwater) {
        float wave = sin(float(texel.y) * 0.6 + ticks() * 0.25) * 2.0 * menuOption_UNDERWATER_DISTORTION;
        lookup.x += int(floor(wave + 0.5));
    }
    ivec2 split = ivec2(int(menuOption_CHROMATIC_ABERRATION), 0);
    vec4 red = viewfinder(lookup + split, size);
    vec4 green = viewfinder(lookup, size);
    vec4 blue = viewfinder(lookup - split, size);
    float alpha = max(green.a, max(red.a, blue.a));
    if (alpha > 0.0) {
        vec3 rgb = vec3(red.r * red.a, green.g * green.a, blue.b * blue.a) / alpha;
        color = vec4(underwater ? mix(rgb, WATER.rgb, 0.35) : rgb, alpha);
        return;
    }
    if (texel.y == waterLine - 1 && ((texel.x + int(ticks() / 4.0)) & 7) < 5) {
        color = vec4(0.6, 0.8, 1.0, 0.6);
        return;
    }
    float bloom = 0.0;
    if (menuOption_BLOOM > 0.5) {
        for (int y = -BLOOM_REACH; y <= BLOOM_REACH; y++) {
            for (int x = -BLOOM_REACH; x <= BLOOM_REACH; x++) {
                int reach = abs(x) + abs(y);
                if (reach > 0 && reach <= BLOOM_REACH && recording(texel + ivec2(x, y), size)) {
                    bloom = max(bloom, 1.0 - float(reach) / float(BLOOM_REACH + 1));
                }
            }
        }
    }
    vec2 centered = abs(texcoord - 0.5) * 2.0;
    float vignette = floor(smoothstep(0.5, 1.4, length(centered)) * 4.0) / 4.0 * menuOption_VIGNETTE * 0.45;
    float glow = bloom * menuOption_BLOOM_STRENGTH;
    if (glow > vignette) {
        color = vec4(vec3(1.0, 0.3, 0.25), min(glow, 1.0));
    } else if (underwater) {
        color = vec4(WATER.rgb * (1.0 - vignette), WATER.a + vignette * 0.5);
    } else {
        color = vec4(vec3(0.0), min(vignette, 0.9));
    }
}

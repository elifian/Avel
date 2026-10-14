#version 410 core

#include "correction.glsl"

const int MODE_RING = 0;
const float TILES = 24.0;
const float TILE_GAP = 0.12;
const float MOSAIC_REGIONS = 5.0;
const float MOSAIC_NOISE = 0.08;
const float RING_INNER = 0.36;
const float RING_OUTER = 0.66;
const float GAP_HALF_ANGLE = 0.3;
const vec3 GROUT = vec3(0.006);
const float PI = 3.14159265;

uniform vec4 stimulusViewport;
uniform int stimulusMode;
uniform int stimulusSeed;
uniform int stimulusNoiseSeed;
uniform float stimulusNoise;
uniform vec3 stimulusBackground;
uniform vec3 stimulusTarget;
uniform float stimulusGap;
uniform bool stimulusCorrected;
uniform vec3 stimulusSimulationRow0;
uniform vec3 stimulusSimulationRow1;
uniform vec3 stimulusSimulationRow2;

layout(location = 0) out vec4 color;

uint hash(uvec3 value) {
    uint h = value.x * 0x8da6b343u ^ value.y * 0xd8163841u ^ value.z * 0xcb1ab31fu;
    h ^= h >> 16u;
    h *= 0x7feb352du;
    h ^= h >> 15u;
    h *= 0x846ca68bu;
    h ^= h >> 16u;
    return h;
}

float random(ivec2 cell, uint seed, uint salt) {
    return float(hash(uvec3(uvec2(cell + 4096), seed * 16u + salt)) & 0xFFFFFFu) / 16777216.0;
}

float angleDistance(float a, float b) {
    float difference = abs(a - b);
    return min(difference, 2.0 * PI - difference);
}

float tileCoverage(vec2 inTile, float pixel) {
    vec2 edge = min(inTile, 1.0 - inTile) - TILE_GAP * 0.5;
    float distance = min(edge.x, edge.y);
    return smoothstep(-pixel, pixel, distance);
}

vec3 ringTile(ivec2 tile, vec2 center) {
    float radius = length(center);
    bool isOnRing = radius > RING_INNER && radius < RING_OUTER
            && angleDistance(atan(center.y, center.x), stimulusGap) > GAP_HALF_ANGLE;
    float luminance = 1.0 + stimulusNoise * (2.0 * random(tile, uint(stimulusNoiseSeed), 3u) - 1.0);
    return luminance * (stimulusBackground + (isOnRing ? stimulusTarget : vec3(0.0)));
}

vec3 hsvToEncoded(vec3 hsv) {
    vec3 channel = clamp(abs(mod(hsv.x * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
    return hsv.z * mix(vec3(1.0), channel, hsv.y);
}

vec3 mosaicTile(ivec2 tile, vec2 center) {
    vec2 scaled = (center + 1.0) * 0.5 * MOSAIC_REGIONS;
    ivec2 home = ivec2(floor(scaled));
    float nearest = 10.0;
    ivec2 owner = home;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 cell = home + ivec2(x, y);
            vec2 site = vec2(cell) + vec2(random(cell, uint(stimulusSeed), 4u), random(cell, uint(stimulusSeed), 5u));
            float siteDistance = length(scaled - site);
            if (siteDistance < nearest) {
                nearest = siteDistance;
                owner = cell;
            }
        }
    }
    vec3 hsv = vec3(random(owner, uint(stimulusSeed), 6u), mix(0.45, 0.9, random(owner, uint(stimulusSeed), 7u)),
            mix(0.45, 0.9, random(owner, uint(stimulusSeed), 8u)));
    float luminance = 1.0 + MOSAIC_NOISE * (2.0 * random(tile, uint(stimulusSeed), 3u) - 1.0);
    vec3 linear = colorToLinear(hsvToEncoded(hsv)) * luminance;
    vec3 simulated = vec3(dot(stimulusSimulationRow0, linear), dot(stimulusSimulationRow1, linear),
            dot(stimulusSimulationRow2, linear));
    return clamp(simulated, 0.0, 1.0);
}

vec3 tiles(vec2 position, float pixel) {
    vec2 scaled = (position + 1.0) * 0.5 * TILES;
    ivec2 tile = ivec2(floor(scaled));
    vec2 center = (vec2(tile) + 0.5) / TILES * 2.0 - 1.0;
    vec3 fill = stimulusMode == MODE_RING ? ringTile(tile, center) : mosaicTile(tile, center);
    return mix(GROUT, fill, tileCoverage(fract(scaled), pixel * TILES * 0.5));
}

void main() {
    vec2 local = (gl_FragCoord.xy - stimulusViewport.xy) / stimulusViewport.zw * 2.0 - 1.0;
    float pixel = 2.0 / stimulusViewport.z;
    vec3 linear = tiles(local, pixel);
    if (stimulusCorrected) {
        linear = colorCorrect(linear);
    }
    float dither = (random(ivec2(gl_FragCoord.xy), uint(stimulusNoiseSeed), 9u) - 0.5) / 255.0;
    color = vec4(clamp(colorToEncoded(max(linear, vec3(0.0))) + dither, 0.0, 1.0), 1.0);
}

#version 150

uniform sampler2D avel_source;
uniform vec2 avel_sourceSize;
uniform vec2 avel_outputSize;

out vec4 avel_fragColor;

// Clamped source columns and rows of the 4x4 footprint, from one left and up of the cell to two right and down.
ivec4 columns;
ivec4 rows;

vec3 fetch(int column, int row) {
    return texelFetch(avel_source, ivec2(columns[column], rows[row]), 0).rgb;
}

float luma(vec3 color) {
    return color.b * 0.5 + (color.r * 0.5 + color.g);
}

// tap is the texel's offset from the cell, centre the sample position pp rotated into the edge direction.
void addTap(inout vec3 sum, inout float weightSum, vec2 tap, vec2 centre, vec2 dir, vec2 len, float lobe, float clip, vec3 color) {
    vec2 v = (vec2(dot(tap, dir), dot(tap, vec2(-dir.y, dir.x))) - centre) * len;
    float distance2 = min(dot(v, v), clip);
    float base = 0.4 * distance2 - 1.0;
    float window = lobe * distance2 - 1.0;
    base *= base;
    window *= window;
    base = 1.5625 * base - 0.5625;
    float weight = base * window;
    sum += color * weight;
    weightSum += weight;
}

void addDirection(inout vec2 dir, inout float len, float weight, float lA, float lB, float lC, float lD, float lE) {
    float dirX = lD - lB;
    float spanX = max(abs(lD - lC), abs(lC - lB));
    float lenX = spanX > 0.0 ? clamp(abs(dirX) / spanX, 0.0, 1.0) : 0.0;
    float dirY = lE - lA;
    float spanY = max(abs(lE - lC), abs(lC - lA));
    float lenY = spanY > 0.0 ? clamp(abs(dirY) / spanY, 0.0, 1.0) : 0.0;
    dir += vec2(dirX, dirY) * weight;
    len += (lenX * lenX + lenY * lenY) * weight;
}

void main() {
    ivec2 maxTexel = ivec2(avel_sourceSize) - 1;
    vec2 position = gl_FragCoord.xy * (avel_sourceSize / avel_outputSize) - 0.5;
    vec2 cell = floor(position);
    vec2 pp = position - cell;
    ivec2 p = ivec2(cell);
    columns = clamp(p.x + ivec4(-1, 0, 1, 2), 0, maxTexel.x);
    rows = clamp(p.y + ivec4(-1, 0, 1, 2), 0, maxTexel.y);

    vec3 b = fetch(1, 0);
    vec3 c = fetch(2, 0);
    vec3 e = fetch(0, 1);
    vec3 f = fetch(1, 1);
    vec3 g = fetch(2, 1);
    vec3 h = fetch(3, 1);
    vec3 i = fetch(0, 2);
    vec3 j = fetch(1, 2);
    vec3 k = fetch(2, 2);
    vec3 l = fetch(3, 2);
    vec3 n = fetch(1, 3);
    vec3 o = fetch(2, 3);

    float bL = luma(b), cL = luma(c), eL = luma(e), fL = luma(f), gL = luma(g), hL = luma(h);
    float iL = luma(i), jL = luma(j), kL = luma(k), lL = luma(l), nL = luma(n), oL = luma(o);

    vec2 dir = vec2(0.0);
    float len = 0.0;
    addDirection(dir, len, (1.0 - pp.x) * (1.0 - pp.y), bL, eL, fL, gL, jL);
    addDirection(dir, len, pp.x * (1.0 - pp.y), cL, fL, gL, hL, kL);
    addDirection(dir, len, (1.0 - pp.x) * pp.y, fL, iL, jL, kL, nL);
    addDirection(dir, len, pp.x * pp.y, gL, jL, kL, lL, oL);

    float dirLength2 = dot(dir, dir);
    bool isFlat = dirLength2 < 1.0 / 32768.0;
    dir = isFlat ? vec2(1.0, 0.0) : dir * inversesqrt(dirLength2);
    len = len * 0.5;
    len *= len;
    float stretch = dot(dir, dir) / max(abs(dir.x), abs(dir.y));
    vec2 len2 = vec2(1.0 + (stretch - 1.0) * len, 1.0 - 0.5 * len);
    float lobe = 0.5 + ((1.0 / 4.0 - 0.04) - 0.5) * len;
    float clip = 1.0 / lobe;

    vec3 minColor = min(min(f, g), min(j, k));
    vec3 maxColor = max(max(f, g), max(j, k));

    vec2 centre = vec2(dot(pp, dir), dot(pp, vec2(-dir.y, dir.x)));
    vec3 sum = vec3(0.0);
    float weightSum = 0.0;
    addTap(sum, weightSum, vec2(0.0, -1.0), centre, dir, len2, lobe, clip, b);
    addTap(sum, weightSum, vec2(1.0, -1.0), centre, dir, len2, lobe, clip, c);
    addTap(sum, weightSum, vec2(-1.0, 1.0), centre, dir, len2, lobe, clip, i);
    addTap(sum, weightSum, vec2(0.0, 1.0), centre, dir, len2, lobe, clip, j);
    addTap(sum, weightSum, vec2(0.0, 0.0), centre, dir, len2, lobe, clip, f);
    addTap(sum, weightSum, vec2(-1.0, 0.0), centre, dir, len2, lobe, clip, e);
    addTap(sum, weightSum, vec2(1.0, 1.0), centre, dir, len2, lobe, clip, k);
    addTap(sum, weightSum, vec2(2.0, 1.0), centre, dir, len2, lobe, clip, l);
    addTap(sum, weightSum, vec2(2.0, 0.0), centre, dir, len2, lobe, clip, h);
    addTap(sum, weightSum, vec2(1.0, 0.0), centre, dir, len2, lobe, clip, g);
    addTap(sum, weightSum, vec2(1.0, 2.0), centre, dir, len2, lobe, clip, o);
    addTap(sum, weightSum, vec2(0.0, 2.0), centre, dir, len2, lobe, clip, n);

    avel_fragColor = vec4(clamp(sum / weightSum, minColor, maxColor), 1.0);
}

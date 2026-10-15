uniform float menuTime;
uniform vec2 menuResolution;
uniform vec2 menuMouse;
uniform vec4 menuAccent;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

float hash(vec2 point) {
    return fract(sin(dot(point, vec2(127.1, 311.7))) * 43758.5453);
}

float hash(ivec2 cell) {
    uint value = uint(cell.x) * 1664525u ^ uint(cell.y) * 1013904223u;
    value ^= value >> 16u;
    value *= 0x7feb352du;
    value ^= value >> 15u;
    value *= 0x846ca68bu;
    value ^= value >> 16u;
    return float(value) / 4294967295.0;
}

float noise(vec2 point) {
    vec2 cell = floor(point);
    vec2 blend = smoothstep(0.0, 1.0, fract(point));
    float bottom = mix(hash(cell), hash(cell + vec2(1.0, 0.0)), blend.x);
    float top = mix(hash(cell + vec2(0.0, 1.0)), hash(cell + vec2(1.0)), blend.x);
    return mix(bottom, top, blend.y);
}

float fbm(vec2 point) {
    float sum = 0.0;
    float weight = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += noise(point) * weight;
        point = point * 2.03 + 11.7;
        weight *= 0.5;
    }
    return sum;
}

const float MENU_TEXELS = 128.0;
const float TICKS_PER_SECOND = 20.0;

vec2 aspectCoord() {
    return texcoord * vec2(menuResolution.x / menuResolution.y, 1.0);
}

ivec2 menuTexel() {
    return ivec2(floor(aspectCoord() * MENU_TEXELS));
}

vec2 pixelCoord() {
    return (vec2(menuTexel()) + 0.5) / MENU_TEXELS;
}

float ticks() {
    return floor(menuTime * TICKS_PER_SECOND);
}

float tickTime() {
    return ticks() / TICKS_PER_SECOND;
}

const float BAYER[16] = float[](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);

float bayer(ivec2 cell) {
    return (BAYER[(cell.y & 3) * 4 + (cell.x & 3)] + 0.5) / 16.0;
}

vec3 tinted(vec3 base, float red, float green, float blue, float intensity) {
    return base * vec3(red, green, blue) * intensity;
}

float vanillaBrightness(float level) {
    float light = level / 15.0;
    return light / (4.0 - 3.0 * light);
}

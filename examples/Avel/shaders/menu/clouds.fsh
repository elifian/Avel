#version 410 core

#include "/menu/common.glsl"

uniform float menuOption_CLOUDS;
uniform float menuOption_CLOUD_COVERAGE;
uniform float menuOption_CLOUD_SPEED;
uniform float menuOption_CLOUD_BRIGHTNESS;
uniform float menuOption_CLOUD_HEIGHT;

const float CELL_WIDTH = 8.0;
const float CELL_HEIGHT = 3.0;

bool cloudAt(vec2 cell) {
    float base = 22.0 + floor((menuOption_CLOUD_HEIGHT - 192.0) / 16.0);
    float threshold = 0.58 - (menuOption_CLOUD_COVERAGE - 1.0) * 0.15;
    return cell.y > base && cell.y < base + 18.0 && noise(cell * vec2(0.18, 0.45)) > threshold;
}

void main() {
    ivec2 texel = menuTexel();
    float scroll = floor(ticks() * menuOption_CLOUD_SPEED / 6.0);
    vec2 cell = floor(vec2((float(texel.x) + scroll) / CELL_WIDTH, float(texel.y) / CELL_HEIGHT));
    if (menuOption_CLOUDS < 0.5 || !cloudAt(cell)) {
        color = vec4(0.0);
        return;
    }
    bool bottomRow = mod(float(texel.y), CELL_HEIGHT) < 1.0 && !cloudAt(cell - vec2(0.0, 1.0));
    bool topRow = mod(float(texel.y), CELL_HEIGHT) >= CELL_HEIGHT - 1.0 && !cloudAt(cell + vec2(0.0, 1.0));
    vec3 shade = bottomRow ? vec3(0.7, 0.72, 0.8) : topRow ? vec3(1.0) : vec3(0.9, 0.9, 0.93);
    color = vec4(shade * menuOption_CLOUD_BRIGHTNESS, 0.8);
}

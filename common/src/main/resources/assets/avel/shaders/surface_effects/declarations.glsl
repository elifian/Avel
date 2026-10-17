const float AVEL_DISSOLVE_UV_CELLS = 64.0;
const float AVEL_RIM_SOFTNESS = 0.05;
const float AVEL_MIN_EDGE_WIDTH = 1.0e-4;
const float AVEL_MIN_CAMERA_DISTANCE = 1.0e-4;

float avel_hash(vec2 cell) {
    return fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453);
}

float avel_dissolveNoise(vec2 uv) {
    vec2 cell = uv * AVEL_DISSOLVE_UV_CELLS;
    vec2 corner = floor(cell);
    vec2 blend = fract(cell);
    blend = blend * blend * (3.0 - 2.0 * blend);
    float bottom = mix(avel_hash(corner), avel_hash(corner + vec2(1.0, 0.0)), blend.x);
    float top = mix(avel_hash(corner + vec2(0.0, 1.0)), avel_hash(corner + vec2(1.0, 1.0)), blend.x);
    return mix(bottom, top, blend.y);
}

bool avel_isDissolved(vec2 uv) {
    return avelObjectDissolve.x > 0.0 && avel_dissolveNoise(uv) < avelObjectDissolve.x;
}

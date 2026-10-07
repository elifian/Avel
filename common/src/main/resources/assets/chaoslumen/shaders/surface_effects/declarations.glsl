const float CHAOSLUMEN_DISSOLVE_UV_CELLS = 64.0;
const float CHAOSLUMEN_RIM_SOFTNESS = 0.05;
const float CHAOSLUMEN_MIN_EDGE_WIDTH = 1.0e-4;
const float CHAOSLUMEN_MIN_CAMERA_DISTANCE = 1.0e-4;

float chaoslumen_hash(vec2 cell) {
    return fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453);
}

float chaoslumen_dissolveNoise(vec2 uv) {
    vec2 cell = uv * CHAOSLUMEN_DISSOLVE_UV_CELLS;
    vec2 corner = floor(cell);
    vec2 blend = fract(cell);
    blend = blend * blend * (3.0 - 2.0 * blend);
    float bottom = mix(chaoslumen_hash(corner), chaoslumen_hash(corner + vec2(1.0, 0.0)), blend.x);
    float top = mix(chaoslumen_hash(corner + vec2(0.0, 1.0)), chaoslumen_hash(corner + vec2(1.0, 1.0)), blend.x);
    return mix(bottom, top, blend.y);
}

bool chaoslumen_isDissolved(vec2 uv) {
    return lumenObjectDissolve.x > 0.0 && chaoslumen_dissolveNoise(uv) < lumenObjectDissolve.x;
}

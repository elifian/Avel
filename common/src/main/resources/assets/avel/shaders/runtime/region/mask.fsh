#version 150

const float INSIDE = 0.75;
const float OUTSIDE = 0.25;
const float SOURCE_MARGIN = 0.002;
const float MASK_THRESHOLD = 0.5;

uniform vec3 avel_row0;
uniform vec3 avel_row1;
uniform vec3 avel_row2;
uniform vec2 avel_size;
uniform int avel_oval;
uniform int avel_hasMask;
uniform float avel_flip;
uniform sampler2D avel_mask;

void main() {
    gl_FragDepth = OUTSIDE;
    vec3 ndc = vec3(gl_FragCoord.xy / avel_size * 2.0 - 1.0, 1.0);
    vec3 surface = vec3(dot(avel_row0, ndc), dot(avel_row1, ndc), dot(avel_row2, ndc));
    if (abs(surface.z) < 1.0e-12) return;
    vec2 uv = surface.xy / surface.z;
    bool inside;
    if (avel_oval != 0) inside = length((uv - 0.5) * 2.0) < 1.0;
    else inside = all(greaterThanEqual(uv, vec2(-SOURCE_MARGIN))) && all(lessThanEqual(uv, vec2(1.0 + SOURCE_MARGIN)));
    if (inside && avel_hasMask != 0) inside = texture(avel_mask, clamp(vec2(mix(uv.x, 1.0 - uv.x, avel_flip), 1.0 - uv.y), 0.0, 1.0)).r >= MASK_THRESHOLD;
    if (inside) gl_FragDepth = INSIDE;
}

#undef frameTimeCounter
vec4 avel_swayPrevious;
vec4 avel_swayCurrent;
float avel_swayDistanceSign;
// One interpolant: x, y and w of the previous clip position, then the distance sign, constant over a draw.
out vec4 avel_swayPreviousClip;

const float EXAMPLE_WIND_LEAVES_AMPLITUDE = 0.04;
const float EXAMPLE_WIND_PLANT_AMPLITUDE = 0.10;
const float EXAMPLE_WIND_SPEED = 1.7;
const float EXAMPLE_WIND_GUST_SPEED = 0.35;

vec2 example_wind_offset(vec3 worldPosition) {
    float time = frameTimeCounter * EXAMPLE_WIND_SPEED;
    float gust = 0.5 + 0.5 * sin(time * EXAMPLE_WIND_GUST_SPEED + worldPosition.x * 0.05 + worldPosition.z * 0.03);
    float swayAlongX = sin(time + worldPosition.x * 0.7 + worldPosition.z * 0.3);
    float swayAlongZ = 0.6 * cos(time * 0.83 + worldPosition.z * 0.6 + worldPosition.y * 0.2);
    return vec2(swayAlongX, swayAlongZ) * (0.6 + 0.4 * gust);
}

const float EXAMPLE_CAUSTICS_SCALE = 1.3;
const float EXAMPLE_CAUSTICS_SPEED = 1.2;
const float EXAMPLE_CAUSTICS_SHARPNESS = 6.0;
const float EXAMPLE_CAUSTICS_BRIGHTNESS = 0.8;
const float EXAMPLE_CAUSTICS_PATTERN_REPEAT = 256.0;
const int EXAMPLE_CAUSTICS_CAMERA_IN_WATER = 1;

float example_caustics_light(vec3 worldPosition, float time) {
    vec2 position = mod(worldPosition.xz + worldPosition.y * 0.5, EXAMPLE_CAUSTICS_PATTERN_REPEAT)
            * EXAMPLE_CAUSTICS_SCALE;
    float moment = time * EXAMPLE_CAUSTICS_SPEED;
    float waveA = sin(position.x + moment + sin(position.y * 1.3 + moment * 0.7));
    float waveB = sin(position.y * 1.1 - moment * 0.9 + sin(position.x * 0.8 - moment * 0.5));
    float ridge = clamp(1.0 - abs(waveA + waveB) * 0.5, 0.0, 1.0);
    return pow(ridge, EXAMPLE_CAUSTICS_SHARPNESS) * EXAMPLE_CAUSTICS_BRIGHTNESS;
}

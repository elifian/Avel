uniform float menuOption_WATER_ALPHA;
uniform float menuOption_WATER_WAVES;
uniform float menuOption_WATER_WAVE_STRENGTH;
uniform float menuOption_WATER_WAVE_SPEED;
uniform float menuOption_SUN_GLINT;
uniform float menuOption_REFLECTION_STRENGTH;
uniform float menuOption_WATER_FOG_DENSITY;

void main() {
    vec3 tint = waterTint();
    ivec2 texel = menuTexel();
    float time = tickTime() * menuOption_WATER_WAVE_SPEED;
    float waves = mix(0.4, menuOption_WATER_WAVE_STRENGTH, menuOption_WATER_WAVES);
    float x = float(texel.x);
    float surface = floor(26.0 + (sin(x * 0.08 + time * 1.2) * 2.0 + sin(x * 0.21 - time)) * waves);
    float y = float(texel.y);
    if (y > surface) {
        color = vec4(0.0);
        return;
    }
    vec2 flow = vec2(texel) * vec2(0.12, 0.25) + vec2(0.0, time * 2.0);
    float streak = step(0.62, noise(flow)) * 0.18 + step(0.75, noise(flow * 1.7 + 9.0)) * 0.12;
    float depth = 1.0 - clamp((surface - y) / 40.0 * menuOption_WATER_FOG_DENSITY, 0.0, 1.0) * 0.6;
    vec3 water = tint * (0.62 + streak) * depth;
    float top = step(surface - 0.5, y);
    vec3 crest = tint * (1.0 + 0.35 * menuOption_REFLECTION_STRENGTH);
    float below = surface - y;
    float path = MENU_TEXELS * menuResolution.x / menuResolution.y * 0.7;
    float halfWidth = 2.0 + below * 0.25;
    float ripple = sin(y * 1.3 + floor(ticks() / 3.0) * 0.9) * (1.0 + below * 0.08);
    float dash = step(0.45, hash(vec2(floor((x - ripple) / 3.0), y + floor(ticks() / 5.0))));
    float reflection = step(abs(x - path - ripple), halfWidth) * dash * step(below, 26.0)
            * (1.0 - below / 26.0) * menuOption_SUN_GLINT * (1.0 - top);
    vec3 sun = vec3(1.0, 0.92, 0.7);
    vec3 body = mix(water, sun, min(reflection * (0.5 + 0.35 * menuOption_REFLECTION_STRENGTH), 1.0));
    color = vec4(mix(body, crest, top), min(0.45 + menuOption_WATER_ALPHA * 0.8 + top * 0.2, 1.0));
}

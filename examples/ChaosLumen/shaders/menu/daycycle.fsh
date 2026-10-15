#version 410 core

#include "/menu/common.glsl"
#include "/menu/celestial.glsl"

uniform float menuOption_SUN_PATH_ROTATION;
uniform float menuOption_SUN_LIGHT;
uniform float menuOption_AMBIENT;
uniform float menuOption_AO_STRENGTH;
uniform float menuOption_MIN_LIGHT;

const float DAY_TICKS = 600.0;

void main() {
    vec2 point = aspectCoord();
    float aspect = menuResolution.x / menuResolution.y;
    float angle = ticks() / DAY_TICKS * 6.2831853;
    vec2 pivot = vec2(aspect * 0.5, 0.05);
    vec2 orbit = vec2(cos(angle) * aspect * 0.38, sin(angle) * 0.7);
    float tilt = radians(menuOption_SUN_PATH_ROTATION);
    orbit = mat2(cos(tilt), sin(tilt), -sin(tilt), cos(tilt)) * orbit;
    vec4 sun = sunTexel(point, pivot + orbit, 0.2, vec3(1.0, 0.88, 0.74) * menuOption_SUN_LIGHT);
    vec4 moon = moonTexel(point, pivot - orbit, 0.12);
    float day = floor(clamp(sin(angle) * 1.5 + 0.3, 0.0, 1.0) * 6.0) / 6.0;
    vec3 sky = mix(vec3(0.02, 0.03, 0.08) * menuOption_MIN_LIGHT, vec3(0.45, 0.62, 0.95), day) * menuOption_AMBIENT;
    float occlusion = floor((1.0 - smoothstep(0.0, 0.25, texcoord.y)) * 4.0) / 4.0 * menuOption_AO_STRENGTH * 0.35;
    vec4 body = sun.a > 0.0 ? sun : moon;
    vec4 backdrop = vec4(sky * (1.0 - occlusion), 0.25 + day * 0.35 + occlusion);
    color = body.a > 0.0 ? vec4(body.rgb, body.a) : backdrop;
}

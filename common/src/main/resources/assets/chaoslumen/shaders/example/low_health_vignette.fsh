#version 120

uniform sampler2D lumen_screen;
uniform float frameTimeCounter;
uniform float example_low_health_Danger;
uniform float example_low_health_Strength;

varying vec2 texcoord;

const vec3 LUMINANCE_WEIGHTS = vec3(0.2126, 0.7152, 0.0722);
const vec3 BLOOD_RED = vec3(0.6, 0.0, 0.02);
const float MAX_DESATURATION = 0.8;
const float CALM_HEARTBEAT_SPEED = 4.0;
const float PANIC_HEARTBEAT_SPEED = 10.0;
const float VIGNETTE_INNER_RADIUS = 0.35;
const float VIGNETTE_OUTER_RADIUS = 0.95;
const float WEAKEST_BEAT = 0.55;
const float CORNER_DISTANCE = 1.4142;

void main() {
    vec3 color = texture2D(lumen_screen, texcoord).rgb;
    float danger = example_low_health_Danger * example_low_health_Strength;
    float gray = dot(color, LUMINANCE_WEIGHTS);
    color = mix(color, vec3(gray), danger * MAX_DESATURATION);

    float heartbeatSpeed = mix(CALM_HEARTBEAT_SPEED, PANIC_HEARTBEAT_SPEED, danger);
    float beat = 0.5 + 0.5 * sin(frameTimeCounter * heartbeatSpeed);
    float distanceToCentre = length(texcoord - 0.5) * CORNER_DISTANCE;
    float edge = smoothstep(VIGNETTE_INNER_RADIUS, VIGNETTE_OUTER_RADIUS, distanceToCentre);
    float vignette = edge * danger * mix(WEAKEST_BEAT, 1.0, beat);
    gl_FragData[0] = vec4(mix(color, BLOOD_RED, vignette), 1.0);
}

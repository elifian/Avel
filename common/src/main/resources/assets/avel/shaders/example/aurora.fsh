#version 150

uniform sampler2D auroraNoise;
uniform float noiseTileBlocks;
uniform vec3 cameraPosition;
uniform float animationSeconds;
uniform float radiansPerPixel;
uniform float visibility;

in vec3 worldRayDirection;

out vec4 fragColor;

const float TAU = 6.28318531;
const float LOOP_SECONDS = 3600.0;
const float CURTAIN_BOTTOM_Y = 240.0;
const float CURTAIN_TOP_Y = 900.0;
const float CURTAIN_HEIGHT = CURTAIN_TOP_Y - CURTAIN_BOTTOM_Y;
const float FADE_START_BLOCKS = 1500.0;
const float FARTHEST_BLOCKS = 6000.0;
const float HORIZON_FADE_HEIGHT = 0.12;
const int SEARCH_STEPS = 24;
const int REFINE_STEPS = 4;
const float SLOPE_PROBE_BLOCKS = 12.0;
const float FOLD_FADE_FROM_STEPS = 1.0;
const float FOLD_FADE_TO_STEPS = 2.0;
const float SHARPEST_BEND = 1e-12;
const float BANDS_PER_TILE = 4.0;

const vec2 VORTEX_START = vec2(0.3, 0.55);
const vec2 VORTEX_DRIFT_CYCLES = vec2(1.0, 2.0);
const float VORTEX_TURNS = 1.0;
const float VORTEX_RADIUS_BLOCKS = 700.0;
const float VORTEX_CYCLES = 5.0;
const float VORTEX_FROM = 0.45;
const float VORTEX_TO = 0.9;
const vec2 BEND_WAVES[3] = vec2[3](vec2(1.0, 1.0), vec2(2.0, -1.0), vec2(3.0, 2.0));
const float BEND_BLOCKS[3] = float[3](380.0, 240.0, 140.0);
const float BEND_CYCLES[3] = float[3](1.0, -2.0, 3.0);
const float BEND_PHASES[3] = float[3](0.0, 0.37, 0.71);
const vec2 SWING_WAVES = vec2(3.0, 1.0);
const float SWING_CYCLES = 5.0;
const vec2 UNREST_WAVES = vec2(2.0, 1.0);
const float UNREST_CYCLES = 7.0;
const float UNREST_FROM = -0.3;
const float UNREST_TO = 0.7;
const float FOLD_BLOCKS = 160.0;
const float CALMEST_FOLDS = 0.3;
const vec2 FOLD_WAVES = vec2(6.0, 2.0);
const float FOLD_CYCLES = 60.0;
const float FOLD_SWING = 0.25;
const float COUNTER_FOLD_BLOCKS = 90.0;
const vec2 COUNTER_FOLD_WAVES = vec2(4.0, -2.0);
const float COUNTER_FOLD_CYCLES = -36.0;
const float CURL_BLOCKS = 30.0;
const vec2 CURL_WAVES = vec2(20.0, 4.0);
const float CURL_CYCLES = 300.0;
const float CURL_SWING = 0.5;

const float ACTIVITY_REPEATS = 2.0;
const float ACTIVITY_ROW_CYCLES = 4.0;
const float ACTIVITY_CYCLES = 12.0;
const float ACTIVE_FROM = 0.54;
const float ACTIVE_TO = 0.68;
const float SURGE_WIDENING = 0.1;
const float SURGE_CYCLES[3] = float[3](3.0, 7.0, 17.0);
const float SURGE_WEIGHTS[3] = float[3](0.5, 0.3, 0.2);
const float SURGE_PHASES[3] = float[3](0.0, 0.3, 0.6);
const float SURGE_FROM = 0.35;
const float SURGE_TO = 0.8;
const float SURGE_LAG = 0.02;
const float SURGE_GAIN = 1.5;
const float PATCH_CYCLES = 450.0;
const float PATCH_DEPTH = 0.35;
const float PATCH_EDGE = 0.15;
const float RAY_REPEATS = 4.0;
const float FLICKER_CYCLES = 600.0;
const float SWAY_BLOCKS = 14.0;
const float SWAY_CYCLES = 500.0;
const float SWAY_PHASE_SPREAD = 4.0;
const float FINE_RAY_SHARE = 0.65;
const float RAY_GAP_BELOW = 0.3;
const float RAY_CORE_ABOVE = 0.8;
const float DIMMEST_RAY = 0.2;
const float FAST_HEIGHT_SHARE = 0.35;
const float LOWEST_RAY_TOP = 0.35;
const float HIGHEST_RAY_TOP = 0.95;
const float SURGE_RAY_LIFT = 0.15;
const float PULSE_REPEATS = 1.0;
const float PULSE_TRAVEL_CYCLES = 60.0;
const float PULSE_PHASE_SPREAD = 0.15;
const float PULSE_FROM = 0.6;
const float PULSE_TO = 0.9;
const float PULSE_GAIN = 0.9;
const float BRIGHTNESS_WAVE_CYCLES = 40.0;
const float BRIGHTNESS_WAVE_EDGE = 0.25;
const float BRIGHTNESS_WAVE_GAIN = 0.6;
const float LOWER_EDGE = 0.08;
const float LOWER_EDGE_SWAY = 0.2;
const float SURGE_EDGE_DROP = 0.05;
const float LOWER_BORDER_SOFTNESS = 0.03;
const float GREEN_UNTIL_RISE = 0.15;
const float PURPLE_FROM_RISE = 0.6;
const float PINK_FRINGE_HEIGHT = 0.06;
const float EDGE_ON_SOFTNESS = 0.25;
const float MAX_FOOTPRINT_STRETCH = 3.0;
const float BRIGHTNESS = 0.4;
const vec3 LOWER_GREEN = vec3(0.3, 1.0, 0.4);
const vec3 LOWER_TEAL = vec3(0.2, 1.0, 0.6);
const vec3 UPPER_PURPLE_RED = vec3(0.7, 0.15, 0.45);
const vec3 SURGE_RED = vec3(0.9, 0.1, 0.3);
const vec3 PINK_FRINGE = vec3(1.0, 0.35, 0.65);
const vec4 NO_LIGHT = vec4(0.0);

float bandSpacingBlocks() {
    return noiseTileBlocks / BANDS_PER_TILE;
}

float loopTurns() {
    return animationSeconds / LOOP_SECONDS;
}

float cycle(float cyclesPerLoop) {
    return fract(cyclesPerLoop * loopTurns());
}

float wave(float turns) {
    return sin(TAU * fract(turns));
}

float turningBlend(vec2 noisePair, float cyclesPerLoop) {
    float angle = TAU * cycle(cyclesPerLoop);
    return dot(noisePair - 0.5, vec2(cos(angle), sin(angle)));
}

vec2 swirled(vec2 worldXZ) {
    vec2 center = noiseTileBlocks * fract(VORTEX_START + VORTEX_DRIFT_CYCLES * loopTurns());
    vec2 offset = worldXZ - center;
    offset -= noiseTileBlocks * round(offset / noiseTileBlocks);
    float strength = smoothstep(VORTEX_FROM, VORTEX_TO, wave(cycle(VORTEX_CYCLES)));
    float angle = TAU * VORTEX_TURNS * strength * exp(-dot(offset,
            offset) / (VORTEX_RADIUS_BLOCKS * VORTEX_RADIUS_BLOCKS));
    vec2 turned = mat2(cos(angle), sin(angle), -sin(angle), cos(angle)) * offset;
    return worldXZ + turned - offset;
}

float bandCoordinate(vec3 direction, float rayBlocks) {
    vec2 worldXZ = swirled(cameraPosition.xz + direction.xz * rayBlocks);
    vec2 tileXZ = worldXZ / noiseTileBlocks;
    float bend = 0.0;
    for (int i = 0; i < 3; i++) {
        bend += BEND_BLOCKS[i] * wave(dot(tileXZ, BEND_WAVES[i]) + cycle(BEND_CYCLES[i]) + BEND_PHASES[i]);
    }
    float swing = wave(dot(tileXZ, SWING_WAVES) + cycle(SWING_CYCLES));
    float unrest = smoothstep(UNREST_FROM, UNREST_TO, wave(dot(tileXZ, UNREST_WAVES) + cycle(UNREST_CYCLES)));
    float folds = FOLD_BLOCKS * mix(CALMEST_FOLDS, 1.0, unrest)
            * wave(dot(tileXZ, FOLD_WAVES) + FOLD_SWING * swing - cycle(FOLD_CYCLES));
    float counterFolds = COUNTER_FOLD_BLOCKS
            * wave(dot(tileXZ, COUNTER_FOLD_WAVES) - FOLD_SWING * swing - cycle(COUNTER_FOLD_CYCLES));
    float curls = CURL_BLOCKS * unrest * wave(dot(tileXZ, CURL_WAVES) + CURL_SWING * swing - cycle(CURL_CYCLES));
    return (worldXZ.y + bend + folds + counterFolds + curls) / bandSpacingBlocks();
}

float falsePosition(float nearBlocks, float nearOffset, float farBlocks, float farOffset) {
    float change = farOffset - nearOffset;
    return change == 0.0 ? nearBlocks : (nearBlocks * farOffset - farBlocks * nearOffset) / change;
}

float refinedCrossing(vec3 direction, float band, float nearBlocks, float nearBand, float farBlocks, float farBand) {
    float nearOffset = nearBand - band;
    float farOffset = farBand - band;
    for (int i = 0; i < REFINE_STEPS; i++) {
        float guessBlocks = falsePosition(nearBlocks, nearOffset, farBlocks, farOffset);
        float guessOffset = bandCoordinate(direction, guessBlocks) - band;
        if (guessOffset * nearOffset > 0.0) {
            nearBlocks = guessBlocks;
            nearOffset = guessOffset;
            farOffset *= 0.5;
        } else {
            farBlocks = guessBlocks;
            farOffset = guessOffset;
            nearOffset *= 0.5;
        }
    }
    return falsePosition(nearBlocks, nearOffset, farBlocks, farOffset);
}

float surge(float along, float bandRow) {
    float turns = loopTurns() + SURGE_LAG * (0.5 + 0.5 * wave(along + bandRow));
    float storm = 0.0;
    for (int i = 0; i < 3; i++) {
        storm += SURGE_WEIGHTS[i] * wave(SURGE_CYCLES[i] * turns + SURGE_PHASES[i]);
    }
    return smoothstep(SURGE_FROM, SURGE_TO, storm);
}

float detailLevel(float footprintBlocks, float texelBlocks) {
    return log2(max(footprintBlocks / texelBlocks, 1.0));
}

vec4 noiseAlongBand(float along, float repeats, float row, float footprintBlocks) {
    float texelBlocks = noiseTileBlocks / (repeats * float(textureSize(auroraNoise, 0).x));
    return textureLod(auroraNoise, vec2(along, row), detailLevel(footprintBlocks, texelBlocks));
}

vec3 curtainLight(vec3 crossing, float band, float rayBlocks, float bandRate) {
    float bandRow = (mod(band, BANDS_PER_TILE) + 0.5) / BANDS_PER_TILE;
    float along = crossing.x / noiseTileBlocks;
    float footprintStretch = 1.0 / max(bandRate, 1.0 / MAX_FOOTPRINT_STRETCH);
    float footprintBlocks = rayBlocks * radiansPerPixel * footprintStretch;
    vec4 activityNoise = noiseAlongBand(along * ACTIVITY_REPEATS, ACTIVITY_REPEATS,
            bandRow + cycle(ACTIVITY_ROW_CYCLES), footprintBlocks);
    float storm = surge(along, bandRow);
    float activity = 0.5 + turningBlend(activityNoise.rg, ACTIVITY_CYCLES);
    float widening = SURGE_WIDENING * storm;
    float glow = smoothstep(ACTIVE_FROM - widening, ACTIVE_TO - widening, activity);
    if (glow <= 0.0) {
        return vec3(0.0);
    }
    float sway = SWAY_BLOCKS / noiseTileBlocks * RAY_REPEATS
            * wave(cycle(SWAY_CYCLES) + SWAY_PHASE_SPREAD * activityNoise.r);
    vec4 rays = noiseAlongBand(along * RAY_REPEATS + sway, RAY_REPEATS, bandRow + cycle(FLICKER_CYCLES),
            footprintBlocks);
    float travel = mod(band, 2.0) < 0.5 ? 1.0 : -1.0;
    float pulseShift = travel * cycle(PULSE_TRAVEL_CYCLES) + PULSE_PHASE_SPREAD * activityNoise.g;
    vec4 pulses = noiseAlongBand(along * PULSE_REPEATS + pulseShift, PULSE_REPEATS, bandRow, footprintBlocks);
    float streak = mix(DIMMEST_RAY, 1.0,
            smoothstep(RAY_GAP_BELOW, RAY_CORE_ABOVE, mix(activityNoise.b, rays.b, FINE_RAY_SHARE)));
    float patchGain = mix(1.0 - PATCH_DEPTH, 1.0 + PATCH_DEPTH,
            smoothstep(-PATCH_EDGE, PATCH_EDGE, turningBlend(activityNoise.rg, PATCH_CYCLES)));
    float pulse = 1.0 + PULSE_GAIN * smoothstep(PULSE_FROM, PULSE_TO, pulses.b) * pulses.a;
    float brightnessWave = 1.0 + BRIGHTNESS_WAVE_GAIN
            * smoothstep(0.0, BRIGHTNESS_WAVE_EDGE, turningBlend(pulses.rg, BRIGHTNESS_WAVE_CYCLES));
    float lowerEdge = LOWER_EDGE + LOWER_EDGE_SWAY * (0.5 - activity) - SURGE_EDGE_DROP * storm;
    float rayTop = mix(LOWEST_RAY_TOP, HIGHEST_RAY_TOP, mix(activityNoise.a, rays.a, FAST_HEIGHT_SHARE))
            + SURGE_RAY_LIFT * storm;
    float aboveEdge = (crossing.y - CURTAIN_BOTTOM_Y) / CURTAIN_HEIGHT - lowerEdge;
    float rise = clamp(aboveEdge / (rayTop - lowerEdge), 0.0, 1.0);
    float lowerBorder = smoothstep(0.0, LOWER_BORDER_SOFTNESS, aboveEdge);
    float fadeUp = (1.0 - rise) * (1.0 - rise);
    vec3 lowerColor = mix(LOWER_GREEN, LOWER_TEAL, activityNoise.g);
    vec3 upperColor = mix(UPPER_PURPLE_RED, SURGE_RED, storm);
    vec3 color = mix(lowerColor, upperColor, smoothstep(GREEN_UNTIL_RISE, PURPLE_FROM_RISE, rise));
    color = mix(color, PINK_FRINGE, storm * (1.0 - smoothstep(0.0, PINK_FRINGE_HEIGHT, aboveEdge)));
    float distanceFade = 1.0 - smoothstep(FADE_START_BLOCKS, FARTHEST_BLOCKS, rayBlocks);
    float edgeOnGain = bandRate / (bandRate * bandRate + EDGE_ON_SOFTNESS * EDGE_ON_SOFTNESS);
    return color * (glow * streak * lowerBorder * fadeUp * edgeOnGain * distanceFade * patchGain * pulse
            * brightnessWave * (1.0 + SURGE_GAIN * storm));
}

vec3 lightAtCrossing(vec3 direction, float band, float nearBlocks, float nearBand, float farBlocks, float farBand,
        float stepBlocks) {
    float crossingBlocks = refinedCrossing(direction, band, nearBlocks, nearBand, farBlocks, farBand);
    float before = bandCoordinate(direction, crossingBlocks - SLOPE_PROBE_BLOCKS);
    float at = bandCoordinate(direction, crossingBlocks);
    float after = bandCoordinate(direction, crossingBlocks + SLOPE_PROBE_BLOCKS);
    float slope = (after - before) / (2.0 * SLOPE_PROBE_BLOCKS);
    float bend = abs(before + after - 2.0 * at) / (SLOPE_PROBE_BLOCKS * SLOPE_PROBE_BLOCKS);
    float foldGapBlocks = 2.0 * abs(slope) / max(bend, SHARPEST_BEND);
    float foldFade = smoothstep(FOLD_FADE_FROM_STEPS * stepBlocks, FOLD_FADE_TO_STEPS * stepBlocks, foldGapBlocks);
    if (foldFade <= 0.0) {
        return vec3(0.0);
    }
    float bandRate = abs(slope) * bandSpacingBlocks();
    vec3 crossing = cameraPosition + direction * crossingBlocks;
    return curtainLight(crossing, band, crossingBlocks, bandRate) * foldFade;
}

vec3 searchCurtains(vec3 direction, float entryBlocks, float exitBlocks) {
    float stepBlocks = (exitBlocks - entryBlocks) / float(SEARCH_STEPS);
    float nearBlocks = entryBlocks;
    float nearBand = bandCoordinate(direction, nearBlocks);
    vec3 light = vec3(0.0);
    for (int i = 1; i <= SEARCH_STEPS; i++) {
        float farBlocks = entryBlocks + stepBlocks * float(i);
        float farBand = bandCoordinate(direction, farBlocks);
        float band = floor(max(nearBand, farBand));
        if (band > min(nearBand, farBand)) {
            light += lightAtCrossing(direction, band, nearBlocks, nearBand, farBlocks, farBand, stepBlocks);
        }
        nearBlocks = farBlocks;
        nearBand = farBand;
    }
    return light;
}

void main() {
    vec3 direction = normalize(worldRayDirection);
    if (direction.y <= 0.0) {
        fragColor = NO_LIGHT;
        return;
    }
    float entryBlocks = max((CURTAIN_BOTTOM_Y - cameraPosition.y) / direction.y, 0.0);
    float exitBlocks = min((CURTAIN_TOP_Y - cameraPosition.y) / direction.y, FARTHEST_BLOCKS);
    if (exitBlocks <= entryBlocks) {
        fragColor = NO_LIGHT;
        return;
    }
    float horizonFade = smoothstep(0.0, HORIZON_FADE_HEIGHT, direction.y);
    vec3 aurora = searchCurtains(direction, entryBlocks, exitBlocks) * (BRIGHTNESS * horizonFade * visibility);
    fragColor = vec4(aurora, 0.0);
}

#version 450 core

#include "/lib/sparks.glsl"
#include "/lib/shore.glsl"

uniform sampler2D depthtex0;

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;

const float SHORE_WIDTH = 0.8;

int materialAt(ivec2 pixel) {
    return lumen_decodeMaterial(texelFetch(surfaceTex, pixel, 0));
}

float shoreAmount(vec3 texel) {
    vec2 block = floor(texel.xz);
    float layer = floor(texel.y);
    float nearest = SHORE_WIDTH;
    for (int x = -1; x <= 1; x++) {
        for (int z = -1; z <= 1; z++) {
            vec2 cell = block + vec2(x, z);
            vec2 gap = max(abs(texel.xz - cell - 0.5) - 0.5, 0.0);
            float distanceToBlock = max(gap.x, gap.y);
            if ((x != 0 || z != 0) && distanceToBlock < nearest && isSolidBlock(ivec3(cell.x, layer, cell.y))) {
                nearest = distanceToBlock;
            }
        }
    }
    return 1.0 - nearest / SHORE_WIDTH;
}

vec3 coolShore(vec3 scene, vec3 world) {
    vec3 texel = lumen_pixelSnap(world, vec3(0.0, 1.0, 0.0));
    float cooling = shoreAmount(texel);
    float crust = step(lumen_hash12(texel.xz * 16.0), cooling * 1.3 - 0.15);
    return mix(scene, scene * vec3(0.35, 0.12, 0.05), max(cooling * 0.45, crust * 0.85));
}

vec3 sparkGlow(vec2 uv, float sceneDistance) {
    vec2 screen = vec2(viewWidth, viewHeight);
    uint count = min(sparkCount[uint(frameCounter & 1)], uint(SPARK_LIMIT));
    vec3 glow = vec3(0.0);
    for (uint i = 0u; i < count; i++) {
        vec4 spark = sparks[i];
        float phase = fract(frameTimeCounter / SPARK_CYCLE + spark.w);
        vec3 drift = vec3(sin(phase * 5.0 + spark.w * 40.0), 0.0, cos(phase * 4.0 + spark.w * 23.0)) * 0.35 * phase;
        vec3 position = spark.xyz + drift + vec3(0.0, phase * SPARK_RISE, 0.0);
        vec3 sparkView = (gbufferModelView * vec4(position - cameraPosition, 1.0)).xyz;
        if (sparkView.z > -0.2 || length(sparkView) > sceneDistance) {
            continue;
        }
        vec2 pixel = (lumen_toScreen(sparkView).xy - uv) * screen;
        float radius = max(gbufferProjection[1][1] * 0.5 * viewHeight * 0.035 / -sparkView.z, 1.2);
        float life = (1.0 - phase) * smoothstep(0.0, 0.08, phase);
        float twinkle = 0.75 + 0.25 * sin(frameTimeCounter * 23.0 + spark.w * 90.0);
        glow += vec3(6.0, 3.2, 0.9) * life * twinkle * exp(-dot(pixel, pixel) / (radius * radius));
    }
    return glow;
}

void main() {
    float depth = texture(depthtex0, texcoord).r;
    vec3 view = lumen_toView(texcoord, depth);
    vec3 scene = texture(sceneTex, texcoord).rgb;
#ifdef LAVA_EDGES
    if (depth < 1.0 && materialAt(ivec2(gl_FragCoord.xy)) == MATERIAL_LAVA) {
        scene = coolShore(scene, lumen_toWorld(view));
    }
#endif
#ifdef LAVA_SPARKS
    scene += sparkGlow(texcoord, depth >= 1.0 ? 1e6 : length(view));
#endif
    color = vec4(scene, 1.0);
}

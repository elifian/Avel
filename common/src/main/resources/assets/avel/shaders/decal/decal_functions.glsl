const float AVEL_DECAL_MIN_FACING = 0.1;
const float AVEL_DECAL_FULL_FACING = 0.4;
const float AVEL_DECAL_MIN_BASE_LUMINANCE = 0.02;
const vec3 AVEL_DECAL_LUMINANCE = vec3(0.2126, 0.7152, 0.0722);
const float AVEL_DECAL_IMAGE_SOURCE = 0.5;
const float AVEL_DECAL_MISSING_SOURCE = 1.5;

float avel_decalLightFactor(vec4 litAlbedo, vec4 baseColor) {
    float baseLuminance = max(dot(baseColor.rgb, AVEL_DECAL_LUMINANCE), AVEL_DECAL_MIN_BASE_LUMINANCE);
    return dot(litAlbedo.rgb, AVEL_DECAL_LUMINANCE) / baseLuminance;
}

void avel_applyDecal(int decalIndex, vec3 gridPosition, inout AvelSurface surface, float lightFactor) {
    int firstTexel = AVEL_DECAL_BASE_TEXEL + decalIndex * AVEL_DECAL_TEXELS_PER_DECAL;
    vec4 centerAndInverseDepth = texelFetch(avel_decals, firstTexel);
    vec4 rightAndOpacity = texelFetch(avel_decals, firstTexel + 1);
    vec4 upAndEmission = texelFetch(avel_decals, firstTexel + 2);
    vec3 offset = gridPosition - centerAndInverseDepth.xyz;
    vec3 decalNormal = normalize(cross(rightAndOpacity.xyz, upAndEmission.xyz));
    vec3 local = vec3(dot(offset, rightAndOpacity.xyz), dot(offset, upAndEmission.xyz),
            dot(offset, decalNormal) * centerAndInverseDepth.w);
    if (any(greaterThan(abs(local), vec3(1.0)))) {
        return;
    }
    float facing = smoothstep(AVEL_DECAL_MIN_FACING, AVEL_DECAL_FULL_FACING,
            dot(surface.normal, decalNormal));
    if (facing <= 0.0) {
        return;
    }
    vec4 uvRect = texelFetch(avel_decals, firstTexel + 3);
    vec4 tint = texelFetch(avel_decals, firstTexel + 4);
    if (tint.w > AVEL_DECAL_MISSING_SOURCE) {
        return;
    }
    vec2 spriteUv = mix(uvRect.xy, uvRect.zw, vec2(local.x * 0.5 + 0.5, 0.5 - local.y * 0.5));
    vec4 texel = tint.w > AVEL_DECAL_IMAGE_SOURCE ? textureLod(avel_decalImages, spriteUv, 0.0)
            : textureLod(avel_surfaceTexture, spriteUv, 0.0);
    float coverage = texel.a * rightAndOpacity.w * facing;
    if (coverage <= 0.0) {
        return;
    }
    surface.albedo.rgb = mix(surface.albedo.rgb, texel.rgb * tint.rgb * lightFactor, coverage);
    surface.emission = max(surface.emission, upAndEmission.w * coverage);
}

void avel_applyDecals(inout AvelSurface surface) {
    vec3 gridPosition = surface.position - avel_decalGridOrigin;
    ivec3 cell = ivec3(floor(gridPosition / float(AVEL_DECAL_CELL_SIZE)));
    ivec3 gridSize = ivec3(AVEL_DECAL_GRID_WIDTH, AVEL_DECAL_GRID_HEIGHT, AVEL_DECAL_GRID_WIDTH);
    if (avel_decalCount == 0 || any(lessThan(cell, ivec3(0))) || any(greaterThanEqual(cell, gridSize))) {
        return;
    }
    int cellIndex = (cell.y * AVEL_DECAL_GRID_WIDTH + cell.z) * AVEL_DECAL_GRID_WIDTH + cell.x;
    vec4 cellRange = texelFetch(avel_decals, cellIndex);
    int firstReference = int(cellRange.x);
    int referenceCount = min(int(cellRange.y), AVEL_DECAL_MAX_PER_CELL);
    float lightFactor = avel_decalLightFactor(surface.albedo, surface.baseColor);
    for (int reference = 0; reference < referenceCount; reference++) {
        int decalIndex = int(texelFetch(avel_decals, firstReference + reference).x);
        avel_applyDecal(decalIndex, gridPosition, surface, lightFactor);
    }
}

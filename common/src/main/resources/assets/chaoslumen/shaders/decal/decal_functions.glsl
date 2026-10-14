const float CHAOSLUMEN_DECAL_MIN_FACING = 0.1;
const float CHAOSLUMEN_DECAL_FULL_FACING = 0.4;
const float CHAOSLUMEN_DECAL_MIN_BASE_LUMINANCE = 0.02;
const vec3 CHAOSLUMEN_DECAL_LUMINANCE = vec3(0.2126, 0.7152, 0.0722);
const float CHAOSLUMEN_DECAL_IMAGE_SOURCE = 0.5;
const float CHAOSLUMEN_DECAL_MISSING_SOURCE = 1.5;

float chaoslumen_decalLightFactor(vec4 litAlbedo, vec4 baseColor) {
    float baseLuminance = max(dot(baseColor.rgb, CHAOSLUMEN_DECAL_LUMINANCE), CHAOSLUMEN_DECAL_MIN_BASE_LUMINANCE);
    return dot(litAlbedo.rgb, CHAOSLUMEN_DECAL_LUMINANCE) / baseLuminance;
}

void chaoslumen_applyDecal(int decalIndex, vec3 gridPosition, inout LumenSurface surface, float lightFactor) {
    int firstTexel = CHAOSLUMEN_DECAL_BASE_TEXEL + decalIndex * CHAOSLUMEN_DECAL_TEXELS_PER_DECAL;
    vec4 centerAndInverseDepth = texelFetch(chaoslumen_decals, firstTexel);
    vec4 rightAndOpacity = texelFetch(chaoslumen_decals, firstTexel + 1);
    vec4 upAndEmission = texelFetch(chaoslumen_decals, firstTexel + 2);
    vec3 offset = gridPosition - centerAndInverseDepth.xyz;
    vec3 decalNormal = normalize(cross(rightAndOpacity.xyz, upAndEmission.xyz));
    vec3 local = vec3(dot(offset, rightAndOpacity.xyz), dot(offset, upAndEmission.xyz),
            dot(offset, decalNormal) * centerAndInverseDepth.w);
    if (any(greaterThan(abs(local), vec3(1.0)))) {
        return;
    }
    float facing = smoothstep(CHAOSLUMEN_DECAL_MIN_FACING, CHAOSLUMEN_DECAL_FULL_FACING,
            dot(surface.normal, decalNormal));
    if (facing <= 0.0) {
        return;
    }
    vec4 uvRect = texelFetch(chaoslumen_decals, firstTexel + 3);
    vec4 tint = texelFetch(chaoslumen_decals, firstTexel + 4);
    if (tint.w > CHAOSLUMEN_DECAL_MISSING_SOURCE) {
        return;
    }
    vec2 spriteUv = mix(uvRect.xy, uvRect.zw, vec2(local.x * 0.5 + 0.5, 0.5 - local.y * 0.5));
    vec4 texel = tint.w > CHAOSLUMEN_DECAL_IMAGE_SOURCE ? textureLod(chaoslumen_decalImages, spriteUv, 0.0)
            : textureLod(lumen_surfaceTexture, spriteUv, 0.0);
    float coverage = texel.a * rightAndOpacity.w * facing;
    if (coverage <= 0.0) {
        return;
    }
    surface.albedo.rgb = mix(surface.albedo.rgb, texel.rgb * tint.rgb * lightFactor, coverage);
    surface.emission = max(surface.emission, upAndEmission.w * coverage);
}

void chaoslumen_applyDecals(inout LumenSurface surface) {
    vec3 gridPosition = surface.position - chaoslumen_decalGridOrigin;
    ivec3 cell = ivec3(floor(gridPosition / float(CHAOSLUMEN_DECAL_CELL_SIZE)));
    ivec3 gridSize = ivec3(CHAOSLUMEN_DECAL_GRID_WIDTH, CHAOSLUMEN_DECAL_GRID_HEIGHT, CHAOSLUMEN_DECAL_GRID_WIDTH);
    if (chaoslumen_decalCount == 0 || any(lessThan(cell, ivec3(0))) || any(greaterThanEqual(cell, gridSize))) {
        return;
    }
    int cellIndex = (cell.y * CHAOSLUMEN_DECAL_GRID_WIDTH + cell.z) * CHAOSLUMEN_DECAL_GRID_WIDTH + cell.x;
    vec4 cellRange = texelFetch(chaoslumen_decals, cellIndex);
    int firstReference = int(cellRange.x);
    int referenceCount = min(int(cellRange.y), CHAOSLUMEN_DECAL_MAX_PER_CELL);
    float lightFactor = chaoslumen_decalLightFactor(surface.albedo, surface.baseColor);
    for (int reference = 0; reference < referenceCount; reference++) {
        int decalIndex = int(texelFetch(chaoslumen_decals, firstReference + reference).x);
        chaoslumen_applyDecal(decalIndex, gridPosition, surface, lightFactor);
    }
}

    vec4 avel_emission = avel_effectEmissionPaletteIndex > 0
            ? avelEmissionPalette[avel_effectEmissionPaletteIndex] : avelDrawEmission;
    if (avel_emission.x > 0.0) {
        vec3 avel_texel = avel_surface.baseColor.rgb;
        float avel_brightest = max(avel_texel.r, max(avel_texel.g, avel_texel.b));
        if (avel_brightest >= avel_emission.y) {
            avel_surface.emission = max(avel_surface.emission, avel_emission.x);
        }
    }
    if (avelObjectGlow.w > 0.0) {
        avel_surface.albedo.rgb = mix(avel_surface.albedo.rgb, avelObjectGlow.rgb, avelObjectGlow.w);
        avel_surface.emission = max(avel_surface.emission, avelObjectGlow.w);
    }
    if (avelObjectOutline.w > 0.0) {
        float avel_cameraDistance = length(avel_surface.position);
        if (avel_cameraDistance > AVEL_MIN_CAMERA_DISTANCE) {
            vec3 avel_toCamera = -avel_surface.position / avel_cameraDistance;
            float avel_facing = abs(dot(avel_surface.normal, avel_toCamera));
            float avel_rimStart = 1.0 - avelObjectOutline.w;
            float avel_rim = smoothstep(avel_rimStart, avel_rimStart + AVEL_RIM_SOFTNESS,
                    1.0 - avel_facing);
            avel_surface.albedo.rgb = mix(avel_surface.albedo.rgb, avelObjectOutline.rgb, avel_rim);
            avel_surface.emission = max(avel_surface.emission, avel_rim);
        }
    }
    if (avelObjectDissolve.x > 0.0) {
        float avel_noise = avel_dissolveNoise(avel_surfaceUv);
        if (avel_noise < avelObjectDissolve.x) {
            discard;
        }
        if (avelObjectDissolve.y > 0.0) {
            float avel_edge = 1.0 - clamp((avel_noise - avelObjectDissolve.x)
                    / max(avelObjectDissolve.y, AVEL_MIN_EDGE_WIDTH), 0.0, 1.0);
            avel_surface.albedo.rgb = mix(avel_surface.albedo.rgb, avelObjectDissolveEdge.rgb, avel_edge);
            avel_surface.emission = max(avel_surface.emission, avel_edge * avelObjectDissolveEdge.w);
        }
    }

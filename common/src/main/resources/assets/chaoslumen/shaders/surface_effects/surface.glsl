    vec4 chaoslumen_emission = chaoslumen_emissionPaletteIndex > 0
            ? lumenEmissionPalette[chaoslumen_emissionPaletteIndex] : lumenDrawEmission;
    if (chaoslumen_emission.x > 0.0) {
        vec3 chaoslumen_texel = lumen_surface.baseColor.rgb;
        float chaoslumen_brightest = max(chaoslumen_texel.r, max(chaoslumen_texel.g, chaoslumen_texel.b));
        if (chaoslumen_brightest >= chaoslumen_emission.y) {
            lumen_surface.emission = max(lumen_surface.emission, chaoslumen_emission.x);
        }
    }
    if (lumenObjectGlow.w > 0.0) {
        lumen_surface.albedo.rgb = mix(lumen_surface.albedo.rgb, lumenObjectGlow.rgb, lumenObjectGlow.w);
        lumen_surface.emission = max(lumen_surface.emission, lumenObjectGlow.w);
    }
    if (lumenObjectOutline.w > 0.0) {
        float chaoslumen_cameraDistance = length(lumen_surface.position);
        if (chaoslumen_cameraDistance > CHAOSLUMEN_MIN_CAMERA_DISTANCE) {
            vec3 chaoslumen_toCamera = -lumen_surface.position / chaoslumen_cameraDistance;
            float chaoslumen_facing = abs(dot(lumen_surface.normal, chaoslumen_toCamera));
            float chaoslumen_rimStart = 1.0 - lumenObjectOutline.w;
            float chaoslumen_rim = smoothstep(chaoslumen_rimStart, chaoslumen_rimStart + CHAOSLUMEN_RIM_SOFTNESS,
                    1.0 - chaoslumen_facing);
            lumen_surface.albedo.rgb = mix(lumen_surface.albedo.rgb, lumenObjectOutline.rgb, chaoslumen_rim);
            lumen_surface.emission = max(lumen_surface.emission, chaoslumen_rim);
        }
    }
    if (lumenObjectDissolve.x > 0.0) {
        float chaoslumen_noise = chaoslumen_dissolveNoise(lumen_surfaceUv);
        if (chaoslumen_noise < lumenObjectDissolve.x) {
            discard;
        }
        if (lumenObjectDissolve.y > 0.0) {
            float chaoslumen_edge = 1.0 - clamp((chaoslumen_noise - lumenObjectDissolve.x)
                    / max(lumenObjectDissolve.y, CHAOSLUMEN_MIN_EDGE_WIDTH), 0.0, 1.0);
            lumen_surface.albedo.rgb = mix(lumen_surface.albedo.rgb, lumenObjectDissolveEdge.rgb, chaoslumen_edge);
            lumen_surface.emission = max(lumen_surface.emission, chaoslumen_edge * lumenObjectDissolveEdge.w);
        }
    }

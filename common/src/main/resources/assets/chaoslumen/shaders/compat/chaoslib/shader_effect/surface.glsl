    vec3 chaoslib_effectNormalIn = normalize(chaoslib_effectNormal);
    ChaosEffectFragment chaoslib_fragment = ChaosEffectFragment(lumen_surface.baseColor, chaoslib_effectUv,
            chaoslib_effectNormalIn, 0.0, chaoslib_effectBone,
            chaoslib_effectHasMask ? texture(chaoslib_effectMask, chaoslib_effectUv) : vec4(0.0));
    chaosEffectFragment(chaoslib_fragment, chaoslib_effectParams, chaoslib_effectTime);
    if (chaoslib_fragment.color != lumen_surface.baseColor) {
        float chaoslib_light = chaoslib_luminance(lumen_surface.albedo.rgb)
                / max(chaoslib_luminance(lumen_surface.baseColor.rgb), CHAOSLIB_DARKEST_LUMINANCE);
        lumen_surface.albedo = vec4(chaoslib_fragment.color.rgb * chaoslib_light, chaoslib_fragment.color.a);
    }
    if (chaoslib_fragment.normal != chaoslib_effectNormalIn) {
        lumen_surface.normal = chaoslib_fragment.normal;
    }
    float chaoslib_glow = clamp(chaoslib_fragment.emissive, 0.0, 1.0);
    if (chaoslib_effectStoresEmission) {
        lumen_surface.emission = max(lumen_surface.emission, chaoslib_glow);
    } else {
        lumen_surface.lightmap.x = max(lumen_surface.lightmap.x, chaoslib_glow);
    }

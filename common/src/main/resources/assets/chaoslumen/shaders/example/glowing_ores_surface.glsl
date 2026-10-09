    if (example_ores_isOre != 0) {
        vec3 example_ores_texel = lumen_surface.baseColor.rgb;
        float example_ores_glowWeight = example_ores_mineralWeight(example_ores_texel) * example_ores_pulse()
                * example_ores_Strength;
        if (EXAMPLE_ORES_HAS_EMISSION) {
            lumen_surface.emission = max(lumen_surface.emission, example_ores_glowWeight);
        } else {
            lumen_surface.albedo.rgb = mix(lumen_surface.albedo.rgb, example_ores_mineralGlow(example_ores_texel),
                    example_ores_glowWeight);
        }
    }

    if (example_ores_isOre != 0) {
        vec3 example_ores_texel = avel_surface.baseColor.rgb;
        float example_ores_glowWeight = example_ores_mineralWeight(example_ores_texel) * example_ores_pulse()
                * example_ores_Strength;
        if (EXAMPLE_ORES_HAS_EMISSION) {
            avel_surface.emission = max(avel_surface.emission, example_ores_glowWeight);
        } else {
            avel_surface.albedo.rgb = mix(avel_surface.albedo.rgb, example_ores_mineralGlow(example_ores_texel),
                    example_ores_glowWeight);
        }
    }

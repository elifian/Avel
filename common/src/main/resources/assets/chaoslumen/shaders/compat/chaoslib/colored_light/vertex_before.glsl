    chaoslib_position = lumen_position;
    vec3 chaoslib_staticLight = texture(lumen_lightmap, vec2(lumen_staticBlockLightmap, lumen_uv2.y)).rgb;
    vec3 chaoslib_skyLight = texture(lumen_lightmap, vec2(CHAOSLIB_SKY_ONLY_LIGHTMAP_U, lumen_uv2.y)).rgb;
    vec3 chaoslib_litLight = max(chaoslib_staticLight, vec3(CHAOSLIB_MIN_TOTAL_LIGHT));
    chaoslib_heldLightTint = vec3(0.0);
    if (lumenDynamicLightCount > 0 || max(chaoslib_HeldLightMainHand.a, chaoslib_HeldLightOffHand.a) > 0.0) {
        vec3 chaoslib_totalLight = texture(lumen_lightmap, lumen_uv2).rgb;
        float chaoslib_eyeDistance = length(lumen_position + relativeEyePosition);
        float chaoslib_blockLevel = chaoslib_lightmapLevel(lumen_uv2.x);
        float chaoslib_mainHandExcess = chaoslib_heldLightExcess(chaoslib_HeldLightMainHand.a, chaoslib_eyeDistance,
                chaoslib_blockLevel);
        float chaoslib_offHandExcess = chaoslib_heldLightExcess(chaoslib_HeldLightOffHand.a, chaoslib_eyeDistance,
                chaoslib_blockLevel);
        float chaoslib_heldLevel = chaoslib_blockLevel + max(chaoslib_mainHandExcess, chaoslib_offHandExcess);
        vec3 chaoslib_heldLitLight = texture(lumen_lightmap,
                vec2(chaoslib_lightmapCoordinate(chaoslib_heldLevel), lumen_uv2.y)).rgb;
        chaoslib_litLight = max(max(chaoslib_heldLitLight, chaoslib_totalLight), vec3(CHAOSLIB_MIN_TOTAL_LIGHT));
        vec3 chaoslib_dynamicLightShare = max(chaoslib_totalLight - chaoslib_staticLight, vec3(0.0)) / chaoslib_litLight;
        vec3 chaoslib_heldLightShare = max(chaoslib_heldLitLight - chaoslib_totalLight, vec3(0.0)) / chaoslib_litLight;
        chaoslib_heldLightTint = chaoslib_heldLightShare * chaoslib_handsHueOffset(chaoslib_mainHandExcess,
                chaoslib_offHandExcess) + chaoslib_dynamicLightShare * (chaoslib_hueOf(lumen_dynamicLightColor.rgb) - 1.0);
    }
    chaoslib_blockLightShare = max(chaoslib_staticLight - chaoslib_skyLight, vec3(0.0)) / chaoslib_litLight;

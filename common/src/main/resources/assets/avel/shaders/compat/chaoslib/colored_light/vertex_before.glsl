    chaoslib_position = avelChunkTransformed != 0
            ? (gbufferModelViewInverse * (modelViewMatrix * vec4(avel_position, 1.0))).xyz : avel_position;
    vec3 chaoslib_staticLight = chaoslib_lightmapAt(vec2(avel_staticBlockLightmap, avel_uv2.y));
    vec3 chaoslib_litLight = max(chaoslib_staticLight, vec3(CHAOSLIB_MIN_TOTAL_LIGHT));
    chaoslib_surfaceTint = CHAOSLIB_SURFACE_TINT * chaoslib_blockLightShare(avel_uv2);
    chaoslib_heldLightTint = vec3(0.0);
    if (avelDynamicLightCount > 0 || max(chaoslib_HeldLightMainHand.a, chaoslib_HeldLightOffHand.a) > 0.0) {
        vec3 chaoslib_totalLight = chaoslib_lightmapAt(avel_uv2);
        float chaoslib_eyeDistance = length(avel_position + relativeEyePosition);
        float chaoslib_blockLevel = chaoslib_lightmapLevel(avel_uv2.x);
        float chaoslib_mainHandExcess = chaoslib_heldLightExcess(chaoslib_HeldLightMainHand.a, chaoslib_eyeDistance,
                chaoslib_blockLevel);
        float chaoslib_offHandExcess = chaoslib_heldLightExcess(chaoslib_HeldLightOffHand.a, chaoslib_eyeDistance,
                chaoslib_blockLevel);
        float chaoslib_heldLevel = chaoslib_blockLevel + max(chaoslib_mainHandExcess, chaoslib_offHandExcess);
        vec3 chaoslib_heldLitLight = chaoslib_lightmapAt(vec2(chaoslib_lightmapCoordinate(chaoslib_heldLevel),
                avel_uv2.y));
        chaoslib_litLight = max(max(chaoslib_heldLitLight, chaoslib_totalLight), vec3(CHAOSLIB_MIN_TOTAL_LIGHT));
        vec3 chaoslib_dynamicLightShare = max(chaoslib_totalLight - chaoslib_staticLight, vec3(0.0)) / chaoslib_litLight;
        vec3 chaoslib_heldLightShare = max(chaoslib_heldLitLight - chaoslib_totalLight, vec3(0.0)) / chaoslib_litLight;
        chaoslib_heldLightTint = chaoslib_heldLightShare * chaoslib_handsHueOffset(chaoslib_mainHandExcess,
                chaoslib_offHandExcess) + chaoslib_dynamicLightShare * (chaos_lightHue(avel_dynamicLightColor.rgb)
                        - 1.0);
    }

    if ((avelDrawFlags & AVEL_DRAW_FLAG_UNLIT) != 0) {
        avel_uv2 = vec2(AVEL_FULL_BRIGHT_LIGHTMAP);
        avel_staticBlockLightmap = avel_uv2.x;
    } else if (avelDynamicLightCount > 0) {
        vec3 avel_dynamicLightPosition = avel_dynamicLightPlayerPosition(avel_position);
#ifdef AVEL_DYNAMIC_LIGHT_CAP
        avel_dynamicLightColor = avel_dynamicLight(avel_dynamicLightPosition,
                AVEL_DYNAMIC_LIGHT_CAP(avel_dynamicLightPosition));
#else
        avel_dynamicLightColor = avel_dynamicLight(avel_dynamicLightPosition);
#endif
        if (avel_dynamicLightColor.w > 0.0) {
            avel_uv2.x = max(avel_uv2.x, avel_dynamicLightmapCoordinate(avel_dynamicLightColor.w));
        }
    }

    if ((lumenDrawFlags & LUMEN_DRAW_FLAG_UNLIT) != 0) {
        lumen_uv2 = vec2(LUMEN_FULL_BRIGHT_LIGHTMAP);
        lumen_staticBlockLightmap = lumen_uv2.x;
    } else if (lumenDynamicLightCount > 0) {
        lumen_dynamicLightColor = lumen_dynamicLight(lumen_dynamicLightPlayerPosition(lumen_position));
        if (lumen_dynamicLightColor.w > 0.0) {
            lumen_uv2.x = max(lumen_uv2.x, lumen_dynamicLightmapCoordinate(lumen_dynamicLightColor.w));
        }
    }

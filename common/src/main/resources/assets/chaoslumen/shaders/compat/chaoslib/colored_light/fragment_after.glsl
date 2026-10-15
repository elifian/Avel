    if (lumenBlockLightTint > 0.0) {
        vec4 chaoslib_levels = vec4(0.0);
        if (chaoslib_HasColorVoxels != 0) {
            chaoslib_levels = chaoslib_colorLevels(chaoslib_position, chaos_facingViewer(
                    cross(dFdx(chaoslib_position), dFdy(chaoslib_position)), -chaoslib_position));
        }
        if (chaoslib_levels.a > 0.0 || chaoslib_heldLightTint != vec3(0.0)) {
#ifdef LUMEN_GCOLOR_LINEAR
            vec3 chaoslib_color = pow(max(lumen_gcolor.rgb, 0.0), vec3(1.0 / CHAOSLIB_DISPLAY_GAMMA));
#else
            vec3 chaoslib_color = lumen_gcolor.rgb;
#endif
            vec3 chaoslib_lightScale = 1.0 + chaoslib_heldLightTint;
            if (chaoslib_levels.a > 0.0) {
                chaoslib_color = chaos_coloredSurface(chaoslib_color, chaoslib_levels, CHAOSLIB_SURFACE_TINT);
                vec3 chaoslib_staticLight = chaoslib_lightmapAt(chaoslib_lightmapCoord);
                vec3 chaoslib_skyLight = chaoslib_lightmapAt(vec2(CHAOSLIB_SKY_ONLY_LIGHTMAP_U,
                        chaoslib_lightmapCoord.y));
                vec3 chaoslib_relit = chaos_coloredLight(chaoslib_staticLight, chaoslib_skyLight, vec3(1.0),
                        chaoslib_levels);
                chaoslib_lightScale *= min(chaoslib_relit / max(chaoslib_staticLight, vec3(CHAOSLIB_MIN_TOTAL_LIGHT)),
                        vec3(CHAOSLIB_MAX_LIGHT_SCALE));
            }
            float chaoslib_scaleLuminance = dot(chaoslib_lightScale, chaos_luminanceWeights);
            chaoslib_lightScale = max(mix(vec3(chaoslib_scaleLuminance), chaoslib_lightScale, CHAOSLIB_SATURATION),
                    0.0);
            chaoslib_color *= mix(vec3(1.0), chaoslib_lightScale, lumenBlockLightTint);
#ifdef LUMEN_GCOLOR_LINEAR
            lumen_gcolor.rgb = pow(chaoslib_color, vec3(CHAOSLIB_DISPLAY_GAMMA));
#else
            lumen_gcolor.rgb = chaoslib_color;
#endif
        }
    }

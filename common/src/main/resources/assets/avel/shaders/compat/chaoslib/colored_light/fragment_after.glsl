    if (avelBlockLightTint > 0.0) {
        vec4 chaoslib_levels = vec4(0.0);
        if (chaoslib_HasColorVoxels != 0) {
            chaoslib_levels = chaoslib_colorLevels(chaoslib_position, chaos_facingViewer(
                    cross(dFdx(chaoslib_position), dFdy(chaoslib_position)), -chaoslib_position));
        }
        if (chaoslib_levels.a > 0.0 || chaoslib_heldLightTint != vec3(0.0)) {
#ifdef AVEL_GCOLOR_LINEAR
            vec3 chaoslib_color = pow(max(avel_gcolor.rgb, 0.0), vec3(1.0 / CHAOSLIB_DISPLAY_GAMMA));
#else
            vec3 chaoslib_color = avel_gcolor.rgb;
#endif
            if (chaoslib_levels.a > 0.0) {
                chaoslib_color = chaos_coloredSurface(chaoslib_color, chaoslib_levels, CHAOSLIB_SURFACE_TINT);
            }
            vec3 chaoslib_lightScale = 1.0 + chaoslib_heldLightTint;
            float chaoslib_scaleLuminance = dot(chaoslib_lightScale, chaos_luminanceWeights);
            chaoslib_lightScale = max(mix(vec3(chaoslib_scaleLuminance), chaoslib_lightScale, CHAOSLIB_SATURATION),
                    0.0);
            chaoslib_color *= mix(vec3(1.0), chaoslib_lightScale, avelBlockLightTint);
#ifdef AVEL_GCOLOR_LINEAR
            avel_gcolor.rgb = pow(chaoslib_color, vec3(CHAOSLIB_DISPLAY_GAMMA));
#else
            avel_gcolor.rgb = chaoslib_color;
#endif
        }
    }

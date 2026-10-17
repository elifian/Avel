#if !defined(AVEL_SURFACE_EMISSION_SOURCE) && defined(AVEL_SURFACE_FORWARD_LIT)
    if (avel_surface.emission > avel_surfaceAsRead.emission) {
        float avel_surfaceGlow = clamp(avel_surface.emission, 0.0, 1.0);
        avel_surface.albedo.rgb = mix(avel_surface.albedo.rgb,
                avel_surface.baseColor.rgb * AVEL_SURFACE_EMISSIVE_BRIGHTNESS, avel_surfaceGlow);
    }
#endif
#ifdef AVEL_SURFACE_ALBEDO_SOURCE
    if (avel_surface.albedo != avel_surfaceAsRead.albedo) {
        AVEL_SURFACE_ALBEDO_SOURCE = AVEL_SURFACE_ALBEDO_ENCODE(avel_surface.AVEL_SURFACE_ALBEDO_MEMBER);
    }
#endif
#ifdef AVEL_SURFACE_NORMAL_SOURCE
    if (avel_surface.normal != avel_surfaceAsRead.normal) {
        vec3 avel_surfaceStoredNormal = avel_surfaceSafeNormalize(avel_surface.normal);
#ifdef AVEL_SURFACE_NORMAL_VIEW_SPACE
        avel_surfaceStoredNormal = mat3(gbufferModelView) * avel_surfaceStoredNormal;
#endif
        AVEL_SURFACE_NORMAL_SOURCE = AVEL_SURFACE_NORMAL_ENCODE(avel_surfaceStoredNormal);
    }
#endif
#ifdef AVEL_SURFACE_SPECULAR_SOURCE
    if (avel_surface.specular != avel_surfaceAsRead.specular) {
        AVEL_SURFACE_SPECULAR_SOURCE = AVEL_SURFACE_SPECULAR_ENCODE(avel_surface.AVEL_SURFACE_SPECULAR_MEMBER);
    }
#endif
#ifdef AVEL_SURFACE_EMISSION_SOURCE
    if (avel_surface.emission != avel_surfaceAsRead.emission) {
        AVEL_SURFACE_EMISSION_SOURCE = AVEL_SURFACE_EMISSION_ENCODE(avel_surface.AVEL_SURFACE_EMISSION_MEMBER);
    }
#endif
#ifdef AVEL_SURFACE_MATERIAL_ID_SOURCE
    if (avel_surface.materialId != avel_surfaceAsRead.materialId) {
        AVEL_SURFACE_MATERIAL_ID_SOURCE =
                AVEL_SURFACE_MATERIAL_ID_ENCODE(avel_surface.AVEL_SURFACE_MATERIAL_ID_MEMBER);
    }
#endif
#ifdef AVEL_SURFACE_LIGHTMAP_SOURCE
    if (avel_surface.lightmap != avel_surfaceAsRead.lightmap) {
        AVEL_SURFACE_LIGHTMAP_SOURCE = AVEL_SURFACE_LIGHTMAP_ENCODE(avel_surface.AVEL_SURFACE_LIGHTMAP_MEMBER);
    }
#endif

#if !defined(LUMEN_SURFACE_EMISSION_SOURCE) && defined(LUMEN_SURFACE_FORWARD_LIT)
    if (lumen_surface.emission > lumen_surfaceAsRead.emission) {
        float lumen_surfaceGlow = clamp(lumen_surface.emission, 0.0, 1.0);
        lumen_surface.albedo.rgb = mix(lumen_surface.albedo.rgb,
                lumen_surface.baseColor.rgb * LUMEN_SURFACE_EMISSIVE_BRIGHTNESS, lumen_surfaceGlow);
    }
#endif
#ifdef LUMEN_SURFACE_ALBEDO_SOURCE
    if (lumen_surface.albedo != lumen_surfaceAsRead.albedo) {
        LUMEN_SURFACE_ALBEDO_SOURCE = LUMEN_SURFACE_ALBEDO_ENCODE(lumen_surface.LUMEN_SURFACE_ALBEDO_MEMBER);
    }
#endif
#ifdef LUMEN_SURFACE_NORMAL_SOURCE
    if (lumen_surface.normal != lumen_surfaceAsRead.normal) {
        vec3 lumen_surfaceStoredNormal = lumen_surfaceSafeNormalize(lumen_surface.normal);
#ifdef LUMEN_SURFACE_NORMAL_VIEW_SPACE
        lumen_surfaceStoredNormal = mat3(gbufferModelView) * lumen_surfaceStoredNormal;
#endif
        LUMEN_SURFACE_NORMAL_SOURCE = LUMEN_SURFACE_NORMAL_ENCODE(lumen_surfaceStoredNormal);
    }
#endif
#ifdef LUMEN_SURFACE_SPECULAR_SOURCE
    if (lumen_surface.specular != lumen_surfaceAsRead.specular) {
        LUMEN_SURFACE_SPECULAR_SOURCE = LUMEN_SURFACE_SPECULAR_ENCODE(lumen_surface.LUMEN_SURFACE_SPECULAR_MEMBER);
    }
#endif
#ifdef LUMEN_SURFACE_EMISSION_SOURCE
    if (lumen_surface.emission != lumen_surfaceAsRead.emission) {
        LUMEN_SURFACE_EMISSION_SOURCE = LUMEN_SURFACE_EMISSION_ENCODE(lumen_surface.LUMEN_SURFACE_EMISSION_MEMBER);
    }
#endif
#ifdef LUMEN_SURFACE_MATERIAL_ID_SOURCE
    if (lumen_surface.materialId != lumen_surfaceAsRead.materialId) {
        LUMEN_SURFACE_MATERIAL_ID_SOURCE =
                LUMEN_SURFACE_MATERIAL_ID_ENCODE(lumen_surface.LUMEN_SURFACE_MATERIAL_ID_MEMBER);
    }
#endif
#ifdef LUMEN_SURFACE_LIGHTMAP_SOURCE
    if (lumen_surface.lightmap != lumen_surfaceAsRead.lightmap) {
        LUMEN_SURFACE_LIGHTMAP_SOURCE = LUMEN_SURFACE_LIGHTMAP_ENCODE(lumen_surface.LUMEN_SURFACE_LIGHTMAP_MEMBER);
    }
#endif

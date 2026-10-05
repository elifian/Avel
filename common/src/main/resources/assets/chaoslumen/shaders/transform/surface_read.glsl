    LumenSurface lumen_surface;
    lumen_surface.baseColor = texture(lumen_surfaceTexture, lumen_surfaceUv, LUMEN_ALBEDO_LOD_BIAS) * lumen_surfaceTint;
    lumen_surface.albedo = lumen_surface.baseColor;
    lumen_surface.normal = lumen_surfaceSafeNormalize(lumen_surfaceNormal);
    lumen_surface.specular = vec4(0.0);
    lumen_surface.emission = 0.0;
    lumen_surface.materialId = lumen_surfaceDefaultMaterialId();
    lumen_surface.lightmap = lumen_surfaceLightmap;
    lumen_surface.position = lumen_surfacePosition;
#ifdef LUMEN_SURFACE_ALBEDO_SOURCE
    lumen_surface.LUMEN_SURFACE_ALBEDO_MEMBER = LUMEN_SURFACE_ALBEDO_DECODE(LUMEN_SURFACE_ALBEDO_SOURCE);
#endif
#ifdef LUMEN_SURFACE_NORMAL_SOURCE
    lumen_surface.normal = LUMEN_SURFACE_NORMAL_DECODE(LUMEN_SURFACE_NORMAL_SOURCE);
#ifdef LUMEN_SURFACE_NORMAL_VIEW_SPACE
    lumen_surface.normal = mat3(gbufferModelViewInverse) * lumen_surface.normal;
#endif
    lumen_surface.normal = lumen_surfaceSafeNormalize(lumen_surface.normal);
#endif
#ifdef LUMEN_SURFACE_SPECULAR_SOURCE
    lumen_surface.LUMEN_SURFACE_SPECULAR_MEMBER = LUMEN_SURFACE_SPECULAR_DECODE(LUMEN_SURFACE_SPECULAR_SOURCE);
#endif
#ifdef LUMEN_SURFACE_EMISSION_SOURCE
    lumen_surface.LUMEN_SURFACE_EMISSION_MEMBER = LUMEN_SURFACE_EMISSION_DECODE(LUMEN_SURFACE_EMISSION_SOURCE);
#endif
#ifdef LUMEN_SURFACE_MATERIAL_ID_SOURCE
    lumen_surface.LUMEN_SURFACE_MATERIAL_ID_MEMBER =
            LUMEN_SURFACE_MATERIAL_ID_DECODE(LUMEN_SURFACE_MATERIAL_ID_SOURCE);
#endif
#ifdef LUMEN_SURFACE_LIGHTMAP_SOURCE
    lumen_surface.LUMEN_SURFACE_LIGHTMAP_MEMBER = LUMEN_SURFACE_LIGHTMAP_DECODE(LUMEN_SURFACE_LIGHTMAP_SOURCE);
#endif
    LumenSurface lumen_surfaceAsRead = lumen_surface;

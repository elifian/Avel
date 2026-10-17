    AvelSurface avel_surface;
    avel_surface.baseColor = texture(avel_surfaceTexture, avel_surfaceUv, AVEL_ALBEDO_LOD_BIAS) * avel_surfaceTint;
    avel_surface.albedo = avel_surface.baseColor;
    avel_surface.normal = avel_surfaceSafeNormalize(avel_surfaceNormal);
    avel_surface.specular = vec4(0.0);
    avel_surface.emission = 0.0;
    avel_surface.materialId = avel_surfaceDefaultMaterialId();
    avel_surface.lightmap = avel_surfaceLightmap;
    avel_surface.position = avel_surfacePosition;
#ifdef AVEL_SURFACE_ALBEDO_SOURCE
    avel_surface.AVEL_SURFACE_ALBEDO_MEMBER = AVEL_SURFACE_ALBEDO_DECODE(AVEL_SURFACE_ALBEDO_SOURCE);
#endif
#ifdef AVEL_SURFACE_NORMAL_SOURCE
    avel_surface.normal = AVEL_SURFACE_NORMAL_DECODE(AVEL_SURFACE_NORMAL_SOURCE);
#ifdef AVEL_SURFACE_NORMAL_VIEW_SPACE
    avel_surface.normal = mat3(gbufferModelViewInverse) * avel_surface.normal;
#endif
    avel_surface.normal = avel_surfaceSafeNormalize(avel_surface.normal);
#endif
#ifdef AVEL_SURFACE_SPECULAR_SOURCE
    avel_surface.AVEL_SURFACE_SPECULAR_MEMBER = AVEL_SURFACE_SPECULAR_DECODE(AVEL_SURFACE_SPECULAR_SOURCE);
#endif
#ifdef AVEL_SURFACE_EMISSION_SOURCE
    avel_surface.AVEL_SURFACE_EMISSION_MEMBER = AVEL_SURFACE_EMISSION_DECODE(AVEL_SURFACE_EMISSION_SOURCE);
#endif
#ifdef AVEL_SURFACE_MATERIAL_ID_SOURCE
    avel_surface.AVEL_SURFACE_MATERIAL_ID_MEMBER =
            AVEL_SURFACE_MATERIAL_ID_DECODE(AVEL_SURFACE_MATERIAL_ID_SOURCE);
#endif
#ifdef AVEL_SURFACE_LIGHTMAP_SOURCE
    avel_surface.AVEL_SURFACE_LIGHTMAP_MEMBER = AVEL_SURFACE_LIGHTMAP_DECODE(AVEL_SURFACE_LIGHTMAP_SOURCE);
#endif
    AvelSurface avel_surfaceAsRead = avel_surface;

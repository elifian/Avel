    lumen_surfaceUv = lumen_uv0;
    lumen_surfaceTint = lumen_color;
    lumen_surfaceLightmap = lumen_uv2;
    lumen_surfaceMaterialId = lumen_entity.x;
    lumen_surfacePosition = (gbufferModelViewInverse * (modelViewMatrix * vec4(lumen_position, 1.0))).xyz;
    lumen_surfaceNormal = mat3(gbufferModelViewInverse) * (mat3(normalMatrix) * lumen_normal);

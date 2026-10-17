    avel_surfaceUv = avel_uv0;
    avel_surfaceTint = avel_color;
    avel_surfaceLightmap = avel_uv2;
    avel_surfaceMaterialId = avel_entity.x;
    avel_surfacePosition = (gbufferModelViewInverse * (modelViewMatrix * vec4(avel_position, 1.0))).xyz;
    avel_surfaceNormal = mat3(gbufferModelViewInverse) * (mat3(normalMatrix) * avel_normal);

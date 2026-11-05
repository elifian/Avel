void avel_vertex_init() {
    avel_flw_main();
    avel_position = flw_vertexPos.xyz - flw_cameraPos;
    avel_color = flw_vertexColor * avelColorModulator;
    avel_uv0 = flw_vertexTexCoord;
    avel_uv1 = vec2(flw_vertexOverlay);
    vec2 avel_flwLight = flw_vertexLight;
#ifdef FLW_EMBEDDED
    FlwLightAo avel_flwEmbeddedLight;
#ifdef AVEL_FLW_LIGHTING_SCENES
    ivec3 avel_flwLightOrigin = flw_vertexLightingSceneId != 0u ? ivec3(0) : flw_renderOrigin;
    if (flw_light(flw_vertexLightingSceneId, flw_vertexLightingPos.xyz, flw_vertexNormal, avel_flwLightOrigin, avel_flwEmbeddedLight)) avel_flwLight = max(avel_flwLight, avel_flwEmbeddedLight.light);
    avel_flwLight.y *= flw_skyLightScale;
#else
    if (flw_light(flw_vertexPos.xyz, flw_vertexNormal, avel_flwEmbeddedLight)) avel_flwLight = max(avel_flwLight, avel_flwEmbeddedLight.light);
#endif
#endif
    avel_uv2 = avel_flwLight + 8.0 / 256.0;
    avel_normal = flw_vertexNormal;
    avel_entity = ivec2(0);
    avel_midTexCoord = avel_uv0;
    vec3 avel_tangentAxis = abs(avel_normal.y) > 0.999 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
    avel_tangent = vec4(normalize(cross(avel_tangentAxis, avel_normal)), 1.0);
    avel_unpackMidBlock(vec4(0.0));
    avel_velocity = vec3(0.0);
#if defined(AVEL_FLW_CULLABLE) && !defined(FLW_EMBEDDED)
    if (avel_flwCullRange > 0.0) {
        vec3 avel_flwOffset = abs(avel_flwInstanceOrigin(_flw_unpackInstance(_flw_baseInstance + gl_InstanceID)) - flw_cameraPos);
        if (max(avel_flwOffset.x, max(avel_flwOffset.y, avel_flwOffset.z)) > avel_flwCullRange) avel_position = vec3(1.0e9, 2.3e9, 4.1e9);
    }
#endif
}

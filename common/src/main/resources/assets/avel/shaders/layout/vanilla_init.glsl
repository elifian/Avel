void avel_vertex_init() {
#if defined AVEL_LOCATION_Position && defined AVEL_LOCATION_ChunkPosition
    avel_position = Position + vec3(ChunkPosition - cameraPositionInt) - cameraPositionFract;
#elif defined AVEL_LOCATION_Position
    avel_position = Position + chunkOffset;
#else
    avel_position = vec3(0.0) + chunkOffset;
#endif
#ifdef AVEL_LOCATION_Color
    avel_color = Color * avelColorModulator;
#else
    avel_color = avelColorModulator;
#endif
#ifdef AVEL_LOCATION_UV0
    avel_uv0 = UV0;
#else
    avel_uv0 = vec2(0.0);
#endif
#ifdef AVEL_LOCATION_UV1
    avel_uv1 = vec2(UV1);
#else
    avel_uv1 = vec2(0.0, 10.0);
#endif
#ifdef AVEL_LOCATION_UV2
    avel_uv2 = (vec2(UV2) + 8.0) / 256.0;
#else
    avel_uv2 = vec2(248.0 / 256.0);
#endif
#ifdef AVEL_LOCATION_Normal
    avel_normal = Normal;
#else
    avel_normal = normalize(modelViewMatrixInverse[3].xyz - avel_position);
#endif
#ifdef AVEL_SUPPLIED_avel_Entity
    avel_entity = avel_Entity;
#else
    avel_entity = ivec2(0);
#endif
#ifdef AVEL_SUPPLIED_avel_MidTexCoord
    avel_midTexCoord = avel_MidTexCoord;
#else
    avel_midTexCoord = avel_uv0;
#endif
#ifdef AVEL_SUPPLIED_avel_Tangent
    avel_tangent = avel_Tangent;
#else
    vec3 avel_tangentAxis = abs(avel_normal.y) > 0.999 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
    avel_tangent = vec4(normalize(cross(avel_tangentAxis, avel_normal)), 1.0);
#endif
#ifdef AVEL_SUPPLIED_avel_MidBlock
    avel_unpackMidBlock(avel_MidBlock);
#else
    avel_unpackMidBlock(vec4(0.0));
#endif
    avel_velocity = vec3(0.0);
}
#undef AVEL_LOCATION_Position
#undef AVEL_LOCATION_Color
#undef AVEL_LOCATION_UV0
#undef AVEL_LOCATION_UV1
#undef AVEL_LOCATION_UV2
#undef AVEL_LOCATION_Normal
#undef AVEL_LOCATION_avel_Entity
#undef AVEL_LOCATION_avel_MidTexCoord
#undef AVEL_LOCATION_avel_Tangent
#undef AVEL_LOCATION_avel_MidBlock
#undef AVEL_SUPPLIED_avel_Entity
#undef AVEL_SUPPLIED_avel_MidTexCoord
#undef AVEL_SUPPLIED_avel_Tangent
#undef AVEL_SUPPLIED_avel_MidBlock
#undef AVEL_LOCATION_ChunkPosition

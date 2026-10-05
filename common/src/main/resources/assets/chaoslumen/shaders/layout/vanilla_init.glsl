void lumen_vertex_init() {
#ifdef LUMEN_LOCATION_Position
    lumen_position = Position + chunkOffset;
#else
    lumen_position = vec3(0.0) + chunkOffset;
#endif
#ifdef LUMEN_LOCATION_Color
    lumen_color = Color * lumenColorModulator;
#else
    lumen_color = lumenColorModulator;
#endif
#ifdef LUMEN_LOCATION_UV0
    lumen_uv0 = UV0;
#else
    lumen_uv0 = vec2(0.0);
#endif
#ifdef LUMEN_LOCATION_UV1
    lumen_uv1 = vec2(UV1);
#else
    lumen_uv1 = vec2(0.0, 10.0);
#endif
#ifdef LUMEN_LOCATION_UV2
    lumen_uv2 = (vec2(UV2) + 8.0) / 256.0;
#else
    lumen_uv2 = vec2(248.0 / 256.0);
#endif
#ifdef LUMEN_LOCATION_Normal
    lumen_normal = Normal;
#else
    lumen_normal = vec3(0.0, 1.0, 0.0);
#endif
#ifdef LUMEN_SUPPLIED_lumen_Entity
    lumen_entity = lumen_Entity;
#else
    lumen_entity = ivec2(0);
#endif
#ifdef LUMEN_SUPPLIED_lumen_MidTexCoord
    lumen_midTexCoord = lumen_MidTexCoord;
#else
    lumen_midTexCoord = lumen_uv0;
#endif
#ifdef LUMEN_SUPPLIED_lumen_Tangent
    lumen_tangent = lumen_Tangent;
#else
    vec3 lumen_tangentAxis = abs(lumen_normal.y) > 0.999 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
    lumen_tangent = vec4(normalize(cross(lumen_tangentAxis, lumen_normal)), 1.0);
#endif
#ifdef LUMEN_SUPPLIED_lumen_MidBlock
    lumen_unpackMidBlock(lumen_MidBlock);
#else
    lumen_unpackMidBlock(vec4(0.0));
#endif
    lumen_velocity = vec3(0.0);
}
#undef LUMEN_LOCATION_Position
#undef LUMEN_LOCATION_Color
#undef LUMEN_LOCATION_UV0
#undef LUMEN_LOCATION_UV1
#undef LUMEN_LOCATION_UV2
#undef LUMEN_LOCATION_Normal
#undef LUMEN_LOCATION_lumen_Entity
#undef LUMEN_LOCATION_lumen_MidTexCoord
#undef LUMEN_LOCATION_lumen_Tangent
#undef LUMEN_LOCATION_lumen_MidBlock
#undef LUMEN_SUPPLIED_lumen_Entity
#undef LUMEN_SUPPLIED_lumen_MidTexCoord
#undef LUMEN_SUPPLIED_lumen_Tangent
#undef LUMEN_SUPPLIED_lumen_MidBlock

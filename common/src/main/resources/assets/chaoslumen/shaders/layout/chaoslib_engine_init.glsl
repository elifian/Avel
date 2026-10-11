void lumen_vertex_init() {
    vec4 skinnedPosition = chaos_skinPosition(vec4(Position, 1.0));
    lumen_position = skinnedPosition.xyz;
    lumen_color = Color * lumenColorModulator;
    lumen_uv0 = UV0;
    lumen_uv1 = vec2(UV1);
    lumen_normal = chaos_skinNormal(Normal);
    lumen_uv2 = (chaos_lightmapCoord(skinnedPosition, lumen_normal).xy + 8.0) / 256.0;
    lumen_entity = lumen_Entity;
    lumen_midTexCoord = lumen_MidTexCoord;
    lumen_tangent = chaos_skinTangent(lumen_Tangent);
    lumen_unpackMidBlock(vec4(0.0));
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

#define AVEL_PREVIOUS_POSITION
vec3 avel_previousPosition;
vec3 avel_vertex_previous_position() { return avel_previousPosition; }
void avel_vertex_init() {
    vec4 skinnedPosition = chaos_skinPosition(vec4(Position, 1.0));
    avel_position = skinnedPosition.xyz;
    avel_color = chaos_engineColor(Color) * avelColorModulator;
    avel_uv0 = UV0;
    avel_uv1 = vec2(chaos_engineOverlay(UV1));
    avel_normal = chaos_skinNormal(Normal);
    avel_uv2 = (chaos_lightmapCoord(skinnedPosition, avel_normal).xy + 8.0) / 256.0;
    avel_entity = avel_Entity;
    avel_midTexCoord = avel_MidTexCoord;
    avel_tangent = chaos_skinTangent(avel_Tangent);
    avel_unpackMidBlock(vec4(0.0));
    avel_previousPosition = chaos_skinPreviousPosition(vec4(Position, 1.0)).xyz;
    avel_velocity = avel_position - avel_previousPosition;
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

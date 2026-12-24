// Flywheel keeps no previous-frame state, so last frame's position comes from running the vertex code again at last
// frame's render clock, with last frame's instance data (AvelFlywheelPreviousInstances) and last frame's embedding matrix.
#define AVEL_PREVIOUS_POSITION
vec3 avel_previousPosition;
vec3 avel_vertex_previous_position() { return avel_previousPosition; }
void avel_vertex_init() {
    avel_flw_renderTicks = flw_renderTicks - avel_flwFrameTicks;
    avel_flw_renderSeconds = flw_renderSeconds - avel_flwFrameTicks / 20.0;
    avel_flwPreviousPass = true;
    avel_flw_main();
    vec3 avel_flwPreviousPos = flw_vertexPos.xyz;
#ifdef FLW_EMBEDDED
    avel_flwPreviousPos = (avel_flwPreviousModel() * (inverse(_flw_modelMatrix) * vec4(avel_flwPreviousPos, 1.0))).xyz;
#endif
    avel_flw_renderTicks = flw_renderTicks;
    avel_flw_renderSeconds = flw_renderSeconds;
    avel_flwPreviousPass = false;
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
    avel_previousPosition = avel_flwPreviousPos - flw_cameraPos;
    avel_velocity = avel_position - avel_previousPosition;
#if defined(AVEL_FLW_CULLABLE) && !defined(FLW_EMBEDDED)
    if (avel_flwCullRange > 0.0) {
        vec3 avel_flwOffset = abs(avel_flwInstanceOrigin(_flw_unpackInstance(AVEL_FLW_INSTANCE_INDEX)) - flw_cameraPos);
        if (max(avel_flwOffset.x, max(avel_flwOffset.y, avel_flwOffset.z)) > avel_flwCullRange) {
            avel_position = vec3(1.0e9, 2.3e9, 4.1e9);
            avel_previousPosition = avel_position;
        }
    }
#endif
}

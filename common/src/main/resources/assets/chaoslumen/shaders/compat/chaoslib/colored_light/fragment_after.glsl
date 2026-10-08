    if (lumenBlockLightTint > 0.0) {
        vec3 chaoslib_tintOffset = chaoslib_heldLightTint;
        if (chaoslib_HasColorVoxels != 0) {
            vec3 chaoslib_faceNormal = cross(dFdx(chaoslib_position), dFdy(chaoslib_position));
            float chaoslib_blockLightPresence = max(chaoslib_blockLightShare.r,
                    max(chaoslib_blockLightShare.g, chaoslib_blockLightShare.b));
            if (chaoslib_blockLightPresence > CHAOSLIB_MIN_BLOCK_LIGHT_SHARE) {
                float chaoslib_faceNormalLength = length(chaoslib_faceNormal);
                if (chaoslib_faceNormalLength > 0.0) {
                    chaoslib_faceNormal /= chaoslib_faceNormalLength;
                    chaoslib_faceNormal *= dot(chaoslib_faceNormal, chaoslib_position) > 0.0 ? -1.0 : 1.0;
                }
                vec3 chaoslib_voxelPosition = chaoslib_position + chaoslib_ColorVolumeCamera
                        + chaoslib_faceNormal * CHAOSLIB_FACE_SAMPLE_DISTANCE - vec3(0.5);
                vec4 chaoslib_light = chaoslib_trilinearColorAt(chaoslib_voxelPosition);
                if (chaoslib_light.a > 0.0) {
                    chaoslib_tintOffset += chaoslib_light.a * chaoslib_blockLightShare
                            * (chaoslib_hueOf(chaoslib_light.rgb) - 1.0);
                }
            }
        }
        lumen_gcolor.rgb *= 1.0 + lumenBlockLightTint * chaoslib_tintOffset;
    }

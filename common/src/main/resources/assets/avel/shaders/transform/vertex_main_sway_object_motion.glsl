    avel_swayDistanceSign = 1.0;
    if (avelChunkTransformed != 0) {
        mat4 avel_objectMotion = avelChunkMotion;
        avel_objectMotion[3].xyz += previousCameraPosition - cameraPosition;
        avel_swayPrevious = projectionMatrix * gbufferModelView * avel_objectMotion * gbufferModelViewInverse
                * projectionMatrixInverse * avel_swayPrevious;
    }

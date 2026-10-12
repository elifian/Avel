    if (lumenChunkTransformed != 0) {
        mat4 lumen_objectMotion = lumenChunkMotion;
        lumen_objectMotion[3].xyz += previousCameraPosition - cameraPosition;
        lumen_swayPrevious = projectionMatrix * gbufferModelView * lumen_objectMotion * gbufferModelViewInverse
                * projectionMatrixInverse * lumen_swayPrevious;
    }

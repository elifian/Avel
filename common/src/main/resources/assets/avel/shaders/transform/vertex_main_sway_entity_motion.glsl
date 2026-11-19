    avel_swayPrevious -= projectionMatrix * (gbufferModelView * vec4(avelEntityMotion, 0.0));
    avel_swayDistanceSign = -1.0;
    // A first-person hand draw moves by its pose alone (AvelHandMotion): avelHandMotion takes its view position back to
    // the previous frame's, and a zero matrix means that pose is unknown.
    if (avelHandMotion[3][3] != 0.0) {
        avel_swayPrevious = projectionMatrix * avelHandMotion * projectionMatrixInverse * avel_swayCurrent;
        avel_swayDistanceSign = 1.0;
    }

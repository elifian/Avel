    ivec2 avel_overlayUv = clamp(ivec2(avel_uv1), ivec2(0), ivec2(15));
    if (avel_overlayUv.y < 8) {
        avel_entityColor = vec4(1.0, 0.0, 0.0, 77.0 / 255.0);
    } else {
        float avel_overlayAlpha = floor((1.0 - float(avel_overlayUv.x) / 15.0 * 0.75) * 255.0) / 255.0;
        avel_entityColor = vec4(1.0, 1.0, 1.0, 1.0 - avel_overlayAlpha);
    }

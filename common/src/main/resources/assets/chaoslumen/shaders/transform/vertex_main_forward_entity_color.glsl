    ivec2 lumen_overlayUv = clamp(ivec2(lumen_uv1), ivec2(0), ivec2(15));
    if (lumen_overlayUv.y < 8) {
        lumen_entityColor = vec4(1.0, 0.0, 0.0, 77.0 / 255.0);
    } else {
        float lumen_overlayAlpha = floor((1.0 - float(lumen_overlayUv.x) / 15.0 * 0.75) * 255.0) / 255.0;
        lumen_entityColor = vec4(1.0, 1.0, 1.0, 1.0 - lumen_overlayAlpha);
    }

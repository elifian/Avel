    if (length(avel_foreignOffset) < avelVanillaFadeStart) {
        ivec2 avel_column = (cameraPositionInt.xz + ivec2(floor(cameraPositionFract.xz + avel_foreignOffset))) >> 4;
        if (texelFetch(avel_vanillaColumns, avel_column & AVEL_VANILLA_COLUMNS_MASK, 0).r > 0.5) discard;
    }

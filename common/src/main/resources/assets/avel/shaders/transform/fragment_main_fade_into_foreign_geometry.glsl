    if (avelVanillaFadeEnd > 0.0) {
        // Dithered like the Distant Horizons fade, so the foreign geometry behind shows through.
        const float avel_bayer[16] = float[16](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);
        ivec2 avel_cell = ivec2(gl_FragCoord.xy) & 3;
        float avel_fade = smoothstep(avelVanillaFadeEnd * 0.8, avelVanillaFadeEnd, avel_vanillaFadeDistance);
        if (avel_fade > (avel_bayer[avel_cell.y * 4 + avel_cell.x] + 0.5) / 16.0) discard;
    }

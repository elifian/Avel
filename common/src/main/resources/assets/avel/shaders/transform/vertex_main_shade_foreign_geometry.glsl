    if (avelBakedShade != 0) {
        float avel_verticalShade = avelBakedShade == 2 ? 0.9 : (3.0 + avel_normal.y) * 0.25;
        avel_color.rgb *= dot(avel_normal * avel_normal, vec3(0.6, avel_verticalShade, 0.8));
    }

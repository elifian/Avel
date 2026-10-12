    if (lumenChunkTransformed != 0 && lumenBakedShade != 0 && dot(lumen_normal, lumen_normal) > 0.0) {
        vec3 lumen_storedNormal = normalize(lumen_normal);
        vec3 lumen_shownNormal = normalize(mat3(lumenChunkModel) * lumen_normal);
        float lumen_storedVertical = lumenBakedShade == 2 ? 0.9 : (3.0 + lumen_storedNormal.y) * 0.25;
        float lumen_shownVertical = lumenBakedShade == 2 ? 0.9 : (3.0 + lumen_shownNormal.y) * 0.25;
        float lumen_storedShade = dot(lumen_storedNormal * lumen_storedNormal, vec3(0.6, lumen_storedVertical, 0.8));
        float lumen_shownShade = dot(lumen_shownNormal * lumen_shownNormal, vec3(0.6, lumen_shownVertical, 0.8));
        lumen_color.rgb *= min(lumen_shownShade, 1.0) / max(lumen_storedShade, 0.1);
    }

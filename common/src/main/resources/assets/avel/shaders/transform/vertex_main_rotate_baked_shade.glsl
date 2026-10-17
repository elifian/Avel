    if (avelChunkTransformed != 0 && avelBakedShade != 0 && dot(avel_normal, avel_normal) > 0.0) {
        vec3 avel_storedNormal = normalize(avel_normal);
        vec3 avel_shownNormal = normalize(mat3(avelChunkModel) * avel_normal);
        float avel_storedVertical = avelBakedShade == 2 ? 0.9 : (3.0 + avel_storedNormal.y) * 0.25;
        float avel_shownVertical = avelBakedShade == 2 ? 0.9 : (3.0 + avel_shownNormal.y) * 0.25;
        float avel_storedShade = dot(avel_storedNormal * avel_storedNormal, vec3(0.6, avel_storedVertical, 0.8));
        float avel_shownShade = dot(avel_shownNormal * avel_shownNormal, vec3(0.6, avel_shownVertical, 0.8));
        avel_color.rgb *= min(avel_shownShade, 1.0) / max(avel_storedShade, 0.1);
    }

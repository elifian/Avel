    if (avelSkyObject == AVEL_SKY_OBJECT_SUN) {
        AVEL_GCOLOR_OUTPUT.rgb *= avelSunColor;
    } else if (avelSkyObject == AVEL_SKY_OBJECT_MOON) {
        AVEL_GCOLOR_OUTPUT.rgb *= avelMoonColor;
    }

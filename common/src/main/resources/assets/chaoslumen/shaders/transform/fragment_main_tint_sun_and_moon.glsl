    if (lumenSkyObject == LUMEN_SKY_OBJECT_SUN) {
        LUMEN_GCOLOR_OUTPUT.rgb *= lumenSunColor;
    } else if (lumenSkyObject == LUMEN_SKY_OBJECT_MOON) {
        LUMEN_GCOLOR_OUTPUT.rgb *= lumenMoonColor;
    }

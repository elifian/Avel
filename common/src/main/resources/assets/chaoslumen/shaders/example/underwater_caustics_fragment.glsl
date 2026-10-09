    if (isEyeInWater == EXAMPLE_CAUSTICS_CAMERA_IN_WATER) {
        float example_caustics_glint = example_caustics_light(example_caustics_worldPosition, frameTimeCounter);
        lumen_gcolor.rgb *= 1.0 + example_caustics_glint * example_caustics_Strength;
    }

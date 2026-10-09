    bool example_wind_isLeaves = EXAMPLE_WIND_IS_LEAVES;
    bool example_wind_isPlantTop = EXAMPLE_WIND_IS_PLANT && lumen_uv0.y < lumen_midTexCoord.y;
    float example_wind_amplitude = example_wind_isLeaves ? EXAMPLE_WIND_LEAVES_AMPLITUDE
            : example_wind_isPlantTop ? EXAMPLE_WIND_PLANT_AMPLITUDE : 0.0;
    if (example_wind_amplitude > 0.0) {
        vec3 example_wind_worldPosition = lumen_position + cameraPosition;
        vec2 example_wind_push = example_wind_offset(example_wind_worldPosition);
        lumen_position.xz += example_wind_push * example_wind_amplitude * example_wind_Wind;
    }

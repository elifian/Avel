#ifdef AVEL_PREVIOUS_POSITION
    vec3 avel_currentPosition = avel_position;
    avel_position = avel_vertex_previous_position();
#endif

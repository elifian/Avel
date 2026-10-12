#ifdef LUMEN_PREVIOUS_POSITION
    vec3 lumen_currentPosition = lumen_position;
    lumen_position = lumen_vertex_previous_position();
#endif

#extension GL_ARB_shader_draw_parameters : require
uint avel_baseInstance() {
    return uint(gl_BaseInstanceARB);
}

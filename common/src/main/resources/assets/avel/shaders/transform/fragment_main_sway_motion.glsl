    // xy: uv motion beyond the camera's (the whole motion for the first-person hand), the current uv taken from
    // gl_FragCoord, which equals the interpolated clip position over its w; z: the writer's view distance, so motion passes
    // can tell whether the sway under a pixel belongs to the surface still visible there, negated for vanilla entities, whose
    // sway covers translation only; w stays 1 so blended draws replace the sway like they replace color.
    avel_swayMotion = vec4(gl_FragCoord.xy / vec2(viewWidth, viewHeight) - (avel_swayPreviousClip.xy / avel_swayPreviousClip.z * 0.5 + 0.5), avel_swayPreviousClip.w / gl_FragCoord.w, 1.0);

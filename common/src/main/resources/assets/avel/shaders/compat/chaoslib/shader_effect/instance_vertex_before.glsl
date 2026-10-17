    ChaosEffectInstance chaoslib_instance = chaos_effectInstance(gl_VertexID);
    ChaosEffectVertex chaoslib_vertex = ChaosEffectVertex(avel_position, avel_normal, avel_uv0, avel_color,
            chaoslib_instance.bone);
    chaosEffectVertex(chaoslib_vertex, chaoslib_instance.params, chaos_EffectTime);
    avel_position = (chaoslib_instance.model * vec4(chaoslib_vertex.position, 1.0)).xyz;
    avel_normal = normalize(chaoslib_instance.normal * chaoslib_vertex.normal);
    avel_uv0 = chaoslib_vertex.uv;
    avel_color = chaoslib_vertex.color;
    chaoslib_effectUv = chaoslib_vertex.uv;
    chaoslib_effectNormal = avel_normal;
    chaoslib_effectParams = chaoslib_instance.params;
    chaoslib_effectBone = chaoslib_instance.bone;
    chaoslib_effectTime = chaos_EffectTime;

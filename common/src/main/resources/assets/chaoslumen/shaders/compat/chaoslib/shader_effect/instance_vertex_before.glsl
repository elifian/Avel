    ChaosEffectInstance chaoslib_instance = chaos_effectInstance(gl_VertexID);
    ChaosEffectVertex chaoslib_vertex = ChaosEffectVertex(lumen_position, lumen_normal, lumen_uv0, lumen_color,
            chaoslib_instance.bone);
    chaosEffectVertex(chaoslib_vertex, chaoslib_instance.params, chaos_EffectTime);
    lumen_position = (chaoslib_instance.model * vec4(chaoslib_vertex.position, 1.0)).xyz;
    lumen_normal = normalize(chaoslib_instance.normal * chaoslib_vertex.normal);
    lumen_uv0 = chaoslib_vertex.uv;
    lumen_color = chaoslib_vertex.color;
    chaoslib_effectUv = chaoslib_vertex.uv;
    chaoslib_effectNormal = lumen_normal;
    chaoslib_effectParams = chaoslib_instance.params;
    chaoslib_effectBone = chaoslib_instance.bone;
    chaoslib_effectTime = chaos_EffectTime;

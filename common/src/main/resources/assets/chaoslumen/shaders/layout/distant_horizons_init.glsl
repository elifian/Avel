const vec3 LUMEN_DH_NORMALS[6] = vec3[](
    vec3(0.0, -1.0, 0.0), vec3(0.0, 1.0, 0.0),
    vec3(0.0, 0.0, -1.0), vec3(0.0, 0.0, 1.0),
    vec3(-1.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0)
);

void lumen_vertex_init() {
    uint metadata = dhPosition.w;
    uint micro = (metadata >> 8u) & 0xffu;
    vec3 microOffset = vec3(
        (micro & 1u) != 0u ? (((micro & 2u) != 0u) ? -0.01 : 0.01) : 0.0,
        0.0,
        (micro & 16u) != 0u ? (((micro & 32u) != 0u) ? -0.01 : 0.01) : 0.0
    );
    uint packedLight = metadata & 0xffu;

    lumen_position = vec3(dhPosition.xyz) + microOffset + dhModelOffset;
    lumen_color = dhColor;
    lumen_uv0 = vec2(0.0);
    lumen_uv1 = vec2(0.0);
    lumen_uv2 = vec2(
        (float(packedLight / 16u) + 0.5) / 16.0,
        (float(packedLight % 16u) + 0.5) / 16.0
    );
    lumen_normal = LUMEN_DH_NORMALS[min(dhData.y, 5u)];
    lumen_midTexCoord = vec2(0.0);
    lumen_tangent = vec4(0.0);
    lumen_midBlock = vec4(0.0);
    lumen_entity = ivec2(int(dhData.x), 0);
    dhMaterialId = int(dhData.x);
}

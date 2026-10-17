uint meta = avel_dhPosition.w;
uint micro = (meta >> 8u) & 0xFFu;
float microX = (micro & 1u) != 0u ? AVEL_DH_MICRO_OFFSET : 0.0;
microX = (micro & 2u) != 0u ? -microX : microX;
float microZ = (micro & 16u) != 0u ? AVEL_DH_MICRO_OFFSET : 0.0;
microZ = (micro & 32u) != 0u ? -microZ : microZ;
uint lights = meta & 0xFFu;
avel_position = vec3(avel_dhPosition.xyz) + vec3(microX, 0.0, microZ) + avel_dhModelOffset;
avel_color = avel_dhColor;
avel_uv2 = vec2((float(lights / 16u) + 0.5) / 16.0, (float(lights % 16u) + 0.5) / 16.0);
avel_normal = AVEL_DH_NORMALS[min(avel_dhData.y, 5u)];
vec3 tangentAxis = abs(avel_normal.y) > 0.5 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
avel_tangent = vec4(normalize(cross(tangentAxis, avel_normal)), 1.0);
dhMaterialId = int(avel_dhData.x);
avel_entity = ivec2(int(avel_dhMaterialBlocks[min(dhMaterialId, 15)]), 0);
vec3 detailPosition = vec3(avel_dhPosition.xyz) / 16.0;
avel_uv0 = abs(avel_normal.y) > 0.5 ? detailPosition.xz : abs(avel_normal.x) > 0.5 ? detailPosition.zy
        : detailPosition.xy;

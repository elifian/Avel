uint meta = lumen_dhPosition.w;
uint micro = (meta >> 8u) & 0xFFu;
float microX = (micro & 1u) != 0u ? LUMEN_DH_MICRO_OFFSET : 0.0;
microX = (micro & 2u) != 0u ? -microX : microX;
float microZ = (micro & 16u) != 0u ? LUMEN_DH_MICRO_OFFSET : 0.0;
microZ = (micro & 32u) != 0u ? -microZ : microZ;
uint lights = meta & 0xFFu;
lumen_position = vec3(lumen_dhPosition.xyz) + vec3(microX, 0.0, microZ) + lumen_dhModelOffset;
lumen_color = lumen_dhColor;
lumen_uv2 = vec2((float(lights / 16u) + 0.5) / 16.0, (float(lights % 16u) + 0.5) / 16.0);
lumen_normal = LUMEN_DH_NORMALS[min(lumen_dhData.y, 5u)];
vec3 tangentAxis = abs(lumen_normal.y) > 0.5 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
lumen_tangent = vec4(normalize(cross(tangentAxis, lumen_normal)), 1.0);
dhMaterialId = int(lumen_dhData.x);
lumen_entity = ivec2(int(lumen_dhMaterialBlocks[min(dhMaterialId, 15)]), 0);
vec3 detailPosition = vec3(lumen_dhPosition.xyz) / 16.0;
lumen_uv0 = abs(lumen_normal.y) > 0.5 ? detailPosition.xz : abs(lumen_normal.x) > 0.5 ? detailPosition.zy
        : detailPosition.xy;

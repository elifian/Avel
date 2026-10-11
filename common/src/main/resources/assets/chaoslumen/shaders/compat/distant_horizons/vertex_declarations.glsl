uniform vec3 lumen_dhModelOffset;
uniform float lumen_dhMaterialBlocks[16];
int dhMaterialId;

const float LUMEN_DH_MICRO_OFFSET = 0.01;
const vec3 LUMEN_DH_NORMALS[6] = vec3[6](vec3(0.0, -1.0, 0.0), vec3(0.0, 1.0, 0.0),
        vec3(0.0, 0.0, -1.0), vec3(0.0, 0.0, 1.0), vec3(-1.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0));

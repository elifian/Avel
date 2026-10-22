uniform vec3 avel_dhModelOffset;
uniform float avel_dhMaterialBlocks[16];
int dhMaterialId;

const float AVEL_DH_MICRO_OFFSET = 0.01;
const vec3 AVEL_DH_NORMALS[6] = vec3[6](vec3(0.0, -1.0, 0.0), vec3(0.0, 1.0, 0.0),
        vec3(0.0, 0.0, -1.0), vec3(0.0, 0.0, 1.0), vec3(-1.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0));
out vec3 avel_dhBlockPosition;
flat out uint avel_dhFace;
flat out uint avel_dhTextureTile;

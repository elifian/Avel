in vec3 avel_dhBlockPosition;
flat in uint avel_dhFace;
flat in uint avel_dhTextureTile;
uniform sampler2D avel_dhBlockAtlas;

// Same face orientation and tile layout as the Distant Horizons terrain shader.
vec2 avel_dhFaceUv() {
    vec3 position = fract(avel_dhBlockPosition);
    switch (avel_dhFace) {
        case 0u: return vec2(position.x, 1.0 - position.z);
        case 1u: return position.xz;
        case 2u: return vec2(1.0 - position.x, 1.0 - position.y);
        case 3u: return vec2(position.x, 1.0 - position.y);
        case 4u: return vec2(position.z, 1.0 - position.y);
        default: return vec2(1.0 - position.z, 1.0 - position.y);
    }
}

// Atlas texels are ratios to the flat LOD color, 0.5 keeps it unchanged.
vec3 avel_foreignShade(vec3 color) {
    if (avel_dhTextureTile == 0u) return color;
    vec2 tileOrigin = vec2(float(avel_dhTextureTile % 256u), float(avel_dhTextureTile / 256u)) * 16.0;
    vec4 tile = texture(avel_dhBlockAtlas, (tileOrigin + avel_dhFaceUv() * 16.0) / vec2(textureSize(avel_dhBlockAtlas, 0)));
    return mix(color, clamp(color * tile.rgb * 2.0, 0.0, 1.0), tile.a);
}

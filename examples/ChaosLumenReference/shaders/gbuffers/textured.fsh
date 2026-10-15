#version 450 core

uniform sampler2D gtexture;
uniform sampler2D lightmap;

in vec2 texcoord;
in vec2 lightmapCoord;
in vec4 tint;

layout(location = 0) out vec4 color;

void main() {
    vec4 albedo = texture(gtexture, texcoord) * tint;
    if (albedo.a < 0.1) {
        discard;
    }
    color = vec4(albedo.rgb * texture(lightmap, lightmapCoord).rgb, albedo.a);
}

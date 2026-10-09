#version 150

uniform sampler2D auroraLight;

in vec2 textureCoordinate;

out vec4 fragColor;

const float INVISIBLE_LIGHT = 1.0 / 1024.0;
const float TAP_OFFSET_TEXELS = 0.5;

vec3 softenedLight() {
    vec2 tap = TAP_OFFSET_TEXELS / vec2(textureSize(auroraLight, 0));
    vec3 sum = texture(auroraLight, textureCoordinate - tap).rgb
            + texture(auroraLight, textureCoordinate + tap).rgb
            + texture(auroraLight, textureCoordinate + vec2(tap.x, -tap.y)).rgb
            + texture(auroraLight, textureCoordinate + vec2(-tap.x, tap.y)).rgb;
    return sum * 0.25;
}

void main() {
    vec3 light = softenedLight();
    if (max(light.r, max(light.g, light.b)) < INVISIBLE_LIGHT) {
        discard;
    }
    fragColor = vec4(light, 0.0);
}

#version 410 core

uniform float menuTime;
uniform vec2 menuResolution;
uniform vec2 menuMouse;
uniform vec4 menuAccent;

layout(location = 0) in vec2 texcoord;
layout(location = 0) out vec4 color;

void main() {
    vec2 pixel = texcoord * menuResolution;
    float pointer = 1.0 - smoothstep(0.0, 0.5, distance(pixel, menuMouse) / menuResolution.y);
    float sweep = 0.5 + 0.5 * sin(texcoord.x * 3.0 - texcoord.y * 2.0 + menuTime * 0.4);
    color = vec4(menuAccent.rgb, pointer * 0.25 + sweep * 0.06);
}

#version 450 core

layout(location = 0) in vec2 texcoord;

layout(location = 0) out vec4 color;

void main() {
    color = texture(sceneTex, texcoord);
    float gray = dot(color.rgb, vec3(0.2126, 0.7152, 0.0722));
    color.rgb = mix(vec3(gray), color.rgb, SATURATION);
#ifdef VIGNETTE
    vec2 centered = texcoord - 0.5;
    color.rgb *= 1.0 - dot(centered, centered);
#endif
}

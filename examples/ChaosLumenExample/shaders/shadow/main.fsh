#version 330 compatibility

uniform sampler2D gtexture;

in vec2 texcoord;
in vec4 tint;
flat in int faint;

const float FAINT_SHADOW_COVERAGE = 0.25;

void main() {
    if (texture(gtexture, texcoord).a * tint.a < 0.1) {
        discard;
    }
    if (faint == 1) {
        ivec2 cell = ivec2(gl_FragCoord.xy) & 3;
        int bayer = ((cell.x ^ cell.y) & 1) * 8 + (cell.y & 1) * 4 + ((cell.x ^ cell.y) & 2) + (cell.y & 2) / 2;
        if ((float(bayer) + 0.5) / 16.0 >= FAINT_SHADOW_COVERAGE) {
            discard;
        }
    }
}

#version 300 es
precision highp float;

in vec2 vTexCoords;
uniform sampler2D uTexture;
out vec4 fragColor;

void main() {
    fragColor = texture(uTexture, vTexCoords);
}
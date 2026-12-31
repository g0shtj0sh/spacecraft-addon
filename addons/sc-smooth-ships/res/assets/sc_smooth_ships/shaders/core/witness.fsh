#version 330

in vec4 mixed;

out vec4 fragColor;

void main() {
    fragColor = abs(fract(mixed) * 2.0 - 1.0);
}

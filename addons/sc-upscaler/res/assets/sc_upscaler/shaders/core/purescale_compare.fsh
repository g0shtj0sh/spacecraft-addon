#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Pipeline;
uniform sampler2D Source;

layout(std140) uniform CmpConfig {
    vec4 SizeInOut;
    float Split;
    vec2 Decalage;     // l'image brute tremble : elle est recalée
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const vec3 DIVIDER = vec3(0.208, 0.760, 0.651);
const float DIVIDER_PX = 1.5;

void main() {
    vec3 col = (texCoord.x < Split)
        ? texture(Pipeline, texCoord).rgb
        : texture(Source, texCoord + Decalage).rgb;

    float px = DIVIDER_PX / SizeInOut.z;
    if (abs(texCoord.x - Split) < px) {
        col = DIVIDER;
    }
    fragColor = vec4(col, 1.0);
}

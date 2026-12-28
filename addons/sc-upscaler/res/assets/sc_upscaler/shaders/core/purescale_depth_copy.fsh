#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform FsrConfig {
    vec4 SizeInOut;
    float Sharpness;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Writes depth into the red channel. On 26.2 the target is R32F (full precision); on 26.1 it is RGBA8
// (no float formats), so red holds 8-bit depth - fine here, as every depth consumer reads only .r and
// the frame-gen hand-depth test is a coarse threshold. No packing needed: the RG16F/R32F targets are
// consumed only by the DLSS path, which is unavailable on 26.1.
void main() {
    fragColor = vec4(texture(InSampler, texCoord).r, 0.0, 0.0, 1.0);
}

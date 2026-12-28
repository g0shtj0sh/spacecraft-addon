#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Final;
uniform sampler2D Hudless;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float uiMask(vec2 uv) {
    vec3 f = texture(Final, uv).rgb;
    vec3 h = texture(Hudless, uv).rgb;
    return smoothstep(0.004, 0.03, length(f - h));
}

void main() {
    // A pixel counts as UI when anything within 2 px differs from the hudless frame.
    // A per-pixel test misses thin borders and text that happen to match the world color,
    // and DLSS-G then fills them with motion-warped world (wavy hotbar, doubled GUI).
    vec2 px = 1.0 / vec2(textureSize(Final, 0));
    float a = 0.0;
    for (int y = -2; y <= 2; ++y)
        for (int x = -2; x <= 2; ++x)
            a = max(a, uiMask(texCoord + vec2(x, y) * px));
    vec3 f = texture(Final, texCoord).rgb;
    vec3 h = texture(Hudless, texCoord).rgb;
    fragColor = vec4(f - (1.0 - a) * h, a);
}

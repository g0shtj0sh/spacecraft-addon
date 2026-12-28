#version 330
#extension GL_ARB_separate_shader_objects : require

// FG CLEAN - a combined artifact denoiser + clarity (contrast-adaptive sharpen) pass run ONLY on
// generated (interpolated) frames. Both terms are gated: Params.x = denoise strength, Params.y = clarity
// strength; either can be zero. Real frames never run this pass, so native detail is never touched.

uniform sampler2D InSampler;

layout(std140) uniform FsrConfig {
    vec4 SizeInOut; // xy = frame size in pixels
    vec4 Params;    // x = denoise strength, y = clarity strength
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 texel = 1.0 / max(SizeInOut.xy, vec2(1.0));
    float dn = clamp(Params.x, 0.0, 1.0);
    float sh = clamp(Params.y, 0.0, 1.0);

    vec3 c = texture(InSampler, texCoord).rgb;

    // 3x3 neighborhood (8 neighbors).
    vec3 n0 = texture(InSampler, texCoord + vec2(-1.0, -1.0) * texel).rgb;
    vec3 n1 = texture(InSampler, texCoord + vec2( 0.0, -1.0) * texel).rgb;
    vec3 n2 = texture(InSampler, texCoord + vec2( 1.0, -1.0) * texel).rgb;
    vec3 n3 = texture(InSampler, texCoord + vec2(-1.0,  0.0) * texel).rgb;
    vec3 n4 = texture(InSampler, texCoord + vec2( 1.0,  0.0) * texel).rgb;
    vec3 n5 = texture(InSampler, texCoord + vec2(-1.0,  1.0) * texel).rgb;
    vec3 n6 = texture(InSampler, texCoord + vec2( 0.0,  1.0) * texel).rgb;
    vec3 n7 = texture(InSampler, texCoord + vec2( 1.0,  1.0) * texel).rgb;

    vec3 mean = (c + n0 + n1 + n2 + n3 + n4 + n5 + n6 + n7) / 9.0;

    vec3 mn = min(c, min(min(min(n0, n1), min(n2, n3)), min(min(n4, n5), min(n6, n7))));
    vec3 mx = max(c, max(max(max(n0, n1), max(n2, n3)), max(max(n4, n5), max(n6, n7))));

    vec3 outc = c;

    if (dn > 0.001) {
        // Edge-aware (bilateral) average: neighbors are weighted by how close their color is to the
        // center, so real edges keep their contrast while flat noise averages out.
        float wsum = 1.0;
        vec3 sum = c;
        vec3 ns[8];
        ns[0] = n0; ns[1] = n1; ns[2] = n2; ns[3] = n3; ns[4] = n4; ns[5] = n5; ns[6] = n6; ns[7] = n7;
        for (int i = 0; i < 8; i++) {
            vec3 d = ns[i] - c;
            float w = exp(-dot(d, d) / 0.02);
            sum += ns[i] * w;
            wsum += w;
        }
        vec3 filtered = sum / wsum;
        // Artifact confidence: how far the center pixel sits from its neighborhood mean. Interpolation
        // speckle / ghost fizz is exactly an isolated pixel that disagrees with its surroundings, so we
        // only replace those - clean, coherent regions (dev ~ 0) are left as-is.
        vec3 dev = c - mean;
        float artifact = clamp(length(dev) * 6.0, 0.0, 1.0);
        outc = mix(c, filtered, artifact * dn);
    }

    if (sh > 0.001) {
        // Contrast-adaptive sharpen: unsharp against the neighborhood mean, then clamp to the local
        // min/max so it restores crispness without ringing/overshoot.
        vec3 sharpened = outc + (outc - mean) * (sh * 1.1);
        outc = clamp(sharpened, mn, mx);
    }

    fragColor = vec4(outc, 1.0);
}

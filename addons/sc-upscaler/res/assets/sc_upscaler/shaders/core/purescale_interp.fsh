#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D ColorA;
uniform sampler2D ColorB;
uniform sampler2D DepthB;
uniform sampler2D DepthA;

layout(std140) uniform InterpConfig {
    mat4 InvMidViewProj;
    mat4 VpA;
    mat4 VpB;
    vec4 DeltaA;
    vec4 DeltaB;
    vec4 Params;
    vec4 Params2; // x: artifact guard 0..1, y: edge fill 0/1
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// The 26.x camera projection uses reversed Z: near is 1, far is 0.
// Preserve the 26.2 near-layer distance, expressed in the actual depth convention.
const float HAND_DEPTH_MIN = 1.0 - 0.93;
bool nearLayer(float depth) {
    return Params2.w > 0.5 ? depth > HAND_DEPTH_MIN : depth < 0.93;
}

vec2 uvToNdc(vec2 uv, float flipY) {
    float y = (flipY > 0.5) ? (1.0 - uv.y) : uv.y;
    return vec2(uv.x, y) * 2.0 - 1.0;
}

vec2 ndcToUv(vec2 ndc, float flipY) {
    vec2 uv = ndc * 0.5 + 0.5;
    if (flipY > 0.5) uv.y = 1.0 - uv.y;
    return uv;
}

bool inBounds(vec2 uv) {
    return uv.x >= 0.0 && uv.x <= 1.0 && uv.y >= 0.0 && uv.y <= 1.0;
}

void main() {
    float zZeroToOne = Params.x;
    float flipY = Params.y;
    float f = Params.z;
    float liveMode = Params.w;

    vec3 hereB = texture(ColorB, texCoord).rgb;

    float d = texture(DepthB, texCoord).r;
    if (nearLayer(d)) {
        // Near layer (hand / held item): not world-reprojected. Snap to the nearest real frame instead
        // of blending, or it doubles on fast turns.
        vec3 handA = texture(ColorA, texCoord).rgb;
        fragColor = vec4((f < 0.5) ? handA : hereB, 1.0);
        return;
    }

    float ndcZ = (zZeroToOne > 0.5) ? d : (d * 2.0 - 1.0);
    vec4 clip = vec4(uvToNdc(texCoord, flipY), ndcZ, 1.0);

    vec4 rel = InvMidViewProj * clip;
    if (abs(rel.w) < 1e-8) {
        fragColor = vec4(hereB, 1.0);
        return;
    }
    vec3 midRel = rel.xyz / rel.w;

    vec4 clipB = VpB * vec4(midRel + DeltaB.xyz, 1.0);
    bool okB = clipB.w > 0.0;
    vec2 uvB = texCoord;
    if (okB) {
        uvB = ndcToUv(clipB.xy / clipB.w, flipY);
        okB = inBounds(uvB);
    }

    if (liveMode > 0.5) {
        // Live-input reprojection. Fade the reprojection offset to zero in a thin screen-border band so
        // the edge relaxes to its own screen position (in-bounds, no stretch) while the interior tracks
        // live look. Params2.z (quality) sets the band width: higher = narrower band.
        float q = Params2.z;
        if (clipB.w <= 0.0) {
            fragColor = vec4(hereB, 1.0);   // behind the live camera (rare)
            return;
        }
        vec2 rawUv = ndcToUv(clipB.xy / clipB.w, flipY);
        float band = (q >= 1.5) ? 0.05 : (q >= 0.5 ? 0.08 : 0.12);
        vec2 ed = min(texCoord, 1.0 - texCoord);
        float taper = smoothstep(0.0, band, min(ed.x, ed.y));
        vec2 warpUv = mix(texCoord, rawUv, taper);
        if (inBounds(warpUv)) {
            fragColor = vec4(texture(ColorB, warpUv).rgb, 1.0);
            return;
        }
        // Out-of-bounds: fill from frame A reprojected to the same pose (BALANCED+), else current frame.
        if (q >= 0.5) {
            vec4 clipA = VpA * vec4(midRel + DeltaA.xyz, 1.0);
            if (clipA.w > 0.0) {
                vec2 uvA = ndcToUv(clipA.xy / clipA.w, flipY);
                if (inBounds(uvA)) {
                    fragColor = vec4(texture(ColorA, uvA).rgb, 1.0);
                    return;
                }
            }
        }
        fragColor = vec4(hereB, 1.0);
        return;
    }

    vec4 clipA = VpA * vec4(midRel + DeltaA.xyz, 1.0);
    bool okA = clipA.w > 0.0;
    vec2 uvA = texCoord;
    if (okA) {
        uvA = ndcToUv(clipA.xy / clipA.w, flipY);
        okA = inBounds(uvA);
    }

    // Ghost-arm guard: if this spot was the hand in frame A (near depth), reject the A sample so the
    // old hand position doesn't bleed into the background here.
    if (okA && nearLayer(texture(DepthA, uvA).r)) {
        okA = false;
    }

    float wA = okA ? max(0.0, 1.0 - f) : 0.0;
    float wB = okB ? f : 0.0;
    vec2 texel = 1.0 / vec2(textureSize(ColorB, 0));
    if (wA + wB <= 1e-5) {
        // Disoccluded: no valid reprojected sample here. Edge fill softens the hard seam between
        // this region and the reprojected image instead of snapping to the raw current pixel.
        if (Params2.y > 0.5) {
            vec3 fill = hereB * 0.4;
            fill += texture(ColorB, texCoord + vec2( 1.5,  0.0) * texel).rgb * 0.15;
            fill += texture(ColorB, texCoord + vec2(-1.5,  0.0) * texel).rgb * 0.15;
            fill += texture(ColorB, texCoord + vec2( 0.0,  1.5) * texel).rgb * 0.15;
            fill += texture(ColorB, texCoord + vec2( 0.0, -1.5) * texel).rgb * 0.15;
            fragColor = vec4(fill, 1.0);
        } else {
            fragColor = vec4(hereB, 1.0);
        }
        return;
    }

    vec3 boxMin = hereB;
    vec3 boxMax = hereB;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec3 s = texture(ColorB, texCoord + vec2(float(x), float(y)) * texel).rgb;
            boxMin = min(boxMin, s);
            boxMax = max(boxMax, s);
        }
    }

    // Artifact guard: 0 keeps the plain 3x3 neighborhood clamp; higher pulls the clamp box toward
    // its center, rejecting ghost trails and halos harder for slightly softer interpolated motion.
    float guard = clamp(Params2.x, 0.0, 1.0);
    vec3 boxCenter = 0.5 * (boxMin + boxMax);
    boxMin = mix(boxMin, boxCenter, guard * 0.6);
    boxMax = mix(boxMax, boxCenter, guard * 0.6);

    vec3 sA = clamp(texture(ColorA, uvA).rgb, boxMin, boxMax);
    vec3 sB = clamp(texture(ColorB, uvB).rgb, boxMin, boxMax);
    vec3 col = (wA * sA + wB * sB) / (wA + wB);

    // Where the two reprojected frames still disagree the pixel is likely artifact (ghost copy,
    // disocclusion mismatch) - bias it toward the freshest real frame in proportion to the guard.
    vec3 dv = abs(sA - sB);
    float disagree = clamp((dv.r + dv.g + dv.b) * 2.0, 0.0, 1.0);
    col = mix(col, sB, guard * disagree * min(1.0, wB * 2.0));

    fragColor = vec4(col, 1.0);
}

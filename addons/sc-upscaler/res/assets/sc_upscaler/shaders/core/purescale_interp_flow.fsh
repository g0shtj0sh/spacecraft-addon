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

// 26.x uses reversed Z (near=1, far=0).
const float HAND_DEPTH_MIN = 1.0 - 0.93;
bool nearLayer(float depth) {
    return Params2.w > 0.5 ? depth > HAND_DEPTH_MIN : depth < 0.93;
}
const int   SEARCH_R = 2;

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

float diff3(vec3 a, vec3 b) {
    vec3 d = abs(a - b);
    return d.r + d.g + d.b;
}

void main() {
    float zZeroToOne = Params.x;
    float flipY = Params.y;
    float f = Params.z;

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
    if (okB) { uvB = ndcToUv(clipB.xy / clipB.w, flipY); okB = inBounds(uvB); }

    vec4 clipA = VpA * vec4(midRel + DeltaA.xyz, 1.0);
    bool okA = clipA.w > 0.0;
    vec2 uvA = texCoord;
    if (okA) { uvA = ndcToUv(clipA.xy / clipA.w, flipY); okA = inBounds(uvA); }
    // Ghost-arm guard (see purescale_interp.fsh): drop the A sample if that spot was the hand in frame A.
    if (okA && nearLayer(texture(DepthA, uvA).r)) { okA = false; }

    vec2 texel = 1.0 / vec2(textureSize(ColorB, 0));
    vec3 a0 = texture(ColorA, uvA).rgb;
    vec3 b0 = texture(ColorB, uvB).rgb;
    float err0 = diff3(a0, b0);
    float bestErr = err0;
    vec2 bestR = vec2(0.0);
    if (okA && okB && err0 > 0.02) {
        for (int y = -SEARCH_R; y <= SEARCH_R; y++) {
            for (int x = -SEARCH_R; x <= SEARCH_R; x++) {
                if (x == 0 && y == 0) continue;
                vec2 r = vec2(float(x), float(y)) * texel;
                vec3 a = texture(ColorA, uvA - r * f).rgb;
                vec3 b = texture(ColorB, uvB + r * (1.0 - f)).rgb;
                float e = diff3(a, b);
                if (e < bestErr) { bestErr = e; bestR = r; }
            }
        }
    }
    float conf = clamp((err0 - bestErr) / max(err0, 1e-3), 0.0, 1.0);
    vec2 sampA = uvA - bestR * f * conf;
    vec2 sampB = uvB + bestR * (1.0 - f) * conf;

    float wA = okA ? max(0.0, 1.0 - f) : 0.0;
    float wB = okB ? f : 0.0;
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

    vec3 sA = clamp(texture(ColorA, sampA).rgb, boxMin, boxMax);
    vec3 sB = clamp(texture(ColorB, sampB).rgb, boxMin, boxMax);
    vec3 col = (wA * sA + wB * sB) / (wA + wB);

    // Where the two reprojected frames still disagree the pixel is likely artifact (ghost copy,
    // disocclusion mismatch) - bias it toward the freshest real frame in proportion to the guard.
    vec3 dv = abs(sA - sB);
    float disagreeW = clamp((dv.r + dv.g + dv.b) * 2.0, 0.0, 1.0);
    col = mix(col, sB, guard * disagreeW * min(1.0, wB * 2.0));

    fragColor = vec4(col, 1.0);
}

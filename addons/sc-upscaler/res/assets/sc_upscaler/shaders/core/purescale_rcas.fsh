#version 330
#extension GL_ARB_separate_shader_objects : require
// RCAS (Robust Contrast Adaptive Sharpening), repris de AMD FidelityFX Super Resolution 1, ffx_fsr1.h, fonction FsrRcasF,
// https://github.com/GPUOpen-Effects/FidelityFX-FSR (a21ffb8). Modifié le 25/12/2026 : écrit en GLSL 330, réduction du bruit
// toujours active, divisions protégées sur le noir et le blanc purs.
//
// Copyright (c) 2021 Advanced Micro Devices, Inc. All rights reserved.
// Permission is hereby granted, free of charge, to any person obtaining a copy
// of this software and associated documentation files(the "Software"), to deal
// in the Software without restriction, including without limitation the rights
// to use, copy, modify, merge, publish, distribute, sublicense, and / or sell
// copies of the Software, and to permit persons to whom the Software is
// furnished to do so, subject to the following conditions :
// The above copyright notice and this permission notice shall be included in
// all copies or substantial portions of the Software.
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR

uniform sampler2D InSampler;

layout(std140) uniform FsrConfig {
    vec4 SizeInOut;
    float Sharpness;   // 0 : aucune netteté ; 1 : le maximum d'AMD
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float LIMITE = 0.25 - 1.0 / 16.0;

ivec2 taille;

vec3 lire(ivec2 p) { return texelFetch(InSampler, clamp(p, ivec2(0), taille - 1), 0).rgb; }

float luma2(vec3 c) { return c.g + 0.5 * (c.r + c.b); }

void main() {
    taille = textureSize(InSampler, 0);
    ivec2 p = ivec2(texCoord * vec2(taille));
    vec3 e = lire(p);
    if (Sharpness <= 0.0001) {
        fragColor = vec4(e, 1.0);
        return;
    }

    //    b
    //  d e f
    //    h
    vec3 b = lire(p + ivec2(0, -1)), d = lire(p + ivec2(-1, 0)), f = lire(p + ivec2(1, 0)), h = lire(p + ivec2(0, 1));
    float bL = luma2(b), dL = luma2(d), eL = luma2(e), fL = luma2(f), hL = luma2(h);

    // Détection du bruit : un point isolé est moins renforcé qu'un vrai bord.
    float etendue = max(max(max(bL, dL), max(eL, fL)), hL) - min(min(min(bL, dL), min(eL, fL)), hL);
    float bruit = 1.0 - 0.5 * clamp(abs(0.25 * (bL + dL + fL + hL) - eL) / max(etendue, 1e-5), 0.0, 1.0);

    // La plus forte netteté qui ne sort pas de 0..1.
    vec3 mn = min(min(b, d), min(f, h)), mx = max(max(b, d), max(f, h));
    vec3 versNoir = min(mn, e) / max(4.0 * mx, vec3(1e-5));
    vec3 versBlanc = (1.0 - max(mx, e)) / min(4.0 * mn - 4.0, vec3(-1e-5));
    vec3 l = max(-versNoir, versBlanc);
    // Réglage du joueur en « stops » comme chez AMD : 100 % = 0, 50 % = 1, 0 % = 2.
    float lobe = max(-LIMITE, min(max(l.r, max(l.g, l.b)), 0.0)) * exp2(-2.0 * (1.0 - clamp(Sharpness, 0.0, 1.0))) * bruit;
    fragColor = vec4(clamp((lobe * (b + d + f + h) + e) / (4.0 * lobe + 1.0), 0.0, 1.0), 1.0);
}

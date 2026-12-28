#version 330
#extension GL_ARB_separate_shader_objects : require
// EASU (Edge Adaptive Spatial Upsampling), repris de AMD FidelityFX Super Resolution 1, ffx_fsr1.h, fonctions FsrEasuF, FsrEasuSetF et
// FsrEasuTapF, https://github.com/GPUOpen-Effects/FidelityFX-FSR (a21ffb8). Modifié le 25/12/2026 : écrit en GLSL 330, lecture point par
// point, tremblement de l'image retiré.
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
    float Sharpness;
    vec2 Decalage;     // tremblement de la petite image, en points : retiré ici, le même détail retombe au même endroit
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

ivec2 taille;

vec3 lire(ivec2 p) { return texelFetch(InSampler, clamp(p, ivec2(0), taille - 1), 0).rgb; }

float luma2(vec3 c) { return c.g + 0.5 * (c.r + c.b); }

//      a
//    b c d
//      e
void bord(inout vec2 dir, inout float len, float w, float a, float b, float c, float d, float e) {
    float x = d - b, y = e - a;
    dir += vec2(x, y) * w;
    float lx = clamp(abs(x) / max(max(abs(d - c), abs(c - b)), 1e-5), 0.0, 1.0);
    float ly = clamp(abs(y) / max(max(abs(e - c), abs(c - a)), 1e-5), 0.0, 1.0);
    len += (lx * lx + ly * ly) * w;
}

void ajouter(inout vec3 somme, inout float poids, vec2 off, vec2 dir, vec2 len, float lob, float clp, vec3 c) {
    vec2 v = vec2(dot(off, dir), dot(off, vec2(-dir.y, dir.x))) * len;
    float d2 = min(dot(v, v), clp);
    float b = 2.0 / 5.0 * d2 - 1.0, a = lob * d2 - 1.0;
    float w = (25.0 / 16.0 * b * b - (25.0 / 16.0 - 1.0)) * a * a;
    somme += c * w;
    poids += w;
}

void main() {
    taille = ivec2(SizeInOut.xy);
    vec2 pp = texCoord * SizeInOut.xy + Decalage - 0.5;
    ivec2 p = ivec2(floor(pp));
    pp -= vec2(p);

    //    b c
    //  e f g h
    //  i j k l
    //    n o
    vec3 b = lire(p + ivec2(0, -1)), c = lire(p + ivec2(1, -1));
    vec3 e = lire(p + ivec2(-1, 0)), f = lire(p), g = lire(p + ivec2(1, 0)), h = lire(p + ivec2(2, 0));
    vec3 i = lire(p + ivec2(-1, 1)), j = lire(p + ivec2(0, 1)), k = lire(p + ivec2(1, 1)), l = lire(p + ivec2(2, 1));
    vec3 n = lire(p + ivec2(0, 2)), o = lire(p + ivec2(1, 2));
    float bL = luma2(b), cL = luma2(c), eL = luma2(e), fL = luma2(f), gL = luma2(g), hL = luma2(h);
    float iL = luma2(i), jL = luma2(j), kL = luma2(k), lL = luma2(l), nL = luma2(n), oL = luma2(o);

    vec2 dir = vec2(0.0);
    float len = 0.0;
    bord(dir, len, (1.0 - pp.x) * (1.0 - pp.y), bL, eL, fL, gL, jL);
    bord(dir, len, pp.x * (1.0 - pp.y), cL, fL, gL, hL, kL);
    bord(dir, len, (1.0 - pp.x) * pp.y, fL, iL, jL, kL, nL);
    bord(dir, len, pp.x * pp.y, gL, jL, kL, lL, oL);

    float d2 = dot(dir, dir);
    dir = d2 < 1.0 / 32768.0 ? vec2(1.0, 0.0) : dir / sqrt(d2);
    len = 0.25 * len * len;
    float etire = 1.0 / max(abs(dir.x), abs(dir.y));
    vec2 len2 = vec2(1.0 + (etire - 1.0) * len, 1.0 - 0.5 * len);
    float lob = 0.5 + (0.25 - 0.04 - 0.5) * len, clp = 1.0 / lob;

    vec3 somme = vec3(0.0);
    float poids = 0.0;
    ajouter(somme, poids, vec2(0.0, -1.0) - pp, dir, len2, lob, clp, b);
    ajouter(somme, poids, vec2(1.0, -1.0) - pp, dir, len2, lob, clp, c);
    ajouter(somme, poids, vec2(-1.0, 0.0) - pp, dir, len2, lob, clp, e);
    ajouter(somme, poids, -pp, dir, len2, lob, clp, f);
    ajouter(somme, poids, vec2(1.0, 0.0) - pp, dir, len2, lob, clp, g);
    ajouter(somme, poids, vec2(2.0, 0.0) - pp, dir, len2, lob, clp, h);
    ajouter(somme, poids, vec2(-1.0, 1.0) - pp, dir, len2, lob, clp, i);
    ajouter(somme, poids, vec2(0.0, 1.0) - pp, dir, len2, lob, clp, j);
    ajouter(somme, poids, vec2(1.0, 1.0) - pp, dir, len2, lob, clp, k);
    ajouter(somme, poids, vec2(2.0, 1.0) - pp, dir, len2, lob, clp, l);
    ajouter(somme, poids, vec2(0.0, 2.0) - pp, dir, len2, lob, clp, n);
    ajouter(somme, poids, vec2(1.0, 2.0) - pp, dir, len2, lob, clp, o);

    // Pas de halo : la couleur reste entre celles des quatre points voisins.
    vec3 mn = min(min(f, g), min(j, k)), mx = max(max(f, g), max(j, k));
    fragColor = vec4(clamp(somme / poids, mn, mx), 1.0);
}

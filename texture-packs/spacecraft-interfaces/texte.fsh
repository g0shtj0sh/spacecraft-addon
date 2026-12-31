#version 330
// SpaceCraft Interfaces : texte normal de Minecraft 26.2 (voir text.vsh).
#if defined(IS_GUI) || defined(IS_SEE_THROUGH)
#define SANS_MONDE
#endif
#ifndef SANS_MONDE
#moj_import <minecraft:fog.glsl>
#endif
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
in vec4 vertexColor;
in vec2 texCoord0;
#ifndef SANS_MONDE
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
#endif
out vec4 fragColor;

void main() {
    vec4 lettre = texture(Sampler0, texCoord0);
#ifdef IS_GRAYSCALE
    lettre = lettre.rrrr;
#endif
    vec4 c = lettre * vertexColor;
#ifndef IS_SEE_THROUGH
    c *= ColorModulator;
#endif
    if (c.a < 0.1) discard;
#ifdef IS_SEE_THROUGH
    c *= ColorModulator;
#endif
#ifndef SANS_MONDE
    c = apply_fog(c, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
    fragColor = c;
}

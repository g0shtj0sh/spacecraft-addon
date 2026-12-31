#version 330
// SpaceCraft Interfaces : texte normal de Minecraft 26.2.
// Un autre pack place plus bas peut remplacer ce fichier pour deplacer des lettres ; ici chaque lettre reste a sa place.
#if defined(IS_GUI) || defined(IS_SEE_THROUGH)
#define SANS_MONDE
#endif
#ifndef SANS_MONDE
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:sample_lightmap.glsl>
#endif
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
out vec4 vertexColor;
out vec2 texCoord0;
#ifndef SANS_MONDE
in ivec2 UV2;
uniform sampler2D Sampler2;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;
#endif

void main() {
    texCoord0 = UV0;
    vertexColor = Color;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
#ifndef SANS_MONDE
    vertexColor *= sample_lightmap(Sampler2, UV2);
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
#endif
}

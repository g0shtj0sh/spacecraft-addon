#version 330
// SpaceUI : les textes sombres des fenêtres deviennent clairs, pour rester lisibles sur le fond foncé.
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
out vec4 vertexColor;
out vec2 texCoord0;

#if defined(IS_GUI) || defined(IS_SEE_THROUGH)
#define FLAT_TEXT
#else
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:sample_lightmap.glsl>
in ivec2 UV2;
uniform sampler2D Sampler2;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;
#endif

bool same(vec3 a, float r, float g, float b) {
    return all(lessThan(abs(a * 255.0 - vec3(r, g, b)), vec3(0.6)));
}

vec3 readable(vec3 ink) {
    if (same(ink, 64.0, 64.0, 64.0)) return vec3(1.0, 0.69, 0.0);       // titres des fenêtres : ambre
    if (same(ink, 104.0, 94.0, 74.0)) return vec3(0.75, 0.79, 0.83);    // table d'enchantement
    if (same(ink, 52.0, 47.0, 37.0)) return vec3(0.42, 0.46, 0.50);     // enchantement trop cher
    return ink;
}

void main() {
    texCoord0 = UV0;
    vertexColor = Color;
#ifdef IS_GUI
    vertexColor.rgb = readable(Color.rgb);
#endif
#ifndef FLAT_TEXT
    vertexColor *= sample_lightmap(Sampler2, UV2);
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
#endif
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}

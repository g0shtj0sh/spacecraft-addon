#version 330
#extension GL_ARB_separate_shader_objects : require

// Un rectangle d'écran par boîte : seuls les pixels que l'objet peut couvrir sont calculés. Le n° de l'objet vient du n° du sommet.

struct Objet {
    vec4 avant[3];
    vec4 local[3];
    vec4 mini;
    vec4 maxi;
    vec4 ecran;      // rectangle en -1..1 : gauche, bas, droite, haut
};

layout(std140) uniform Mouvement {
    mat4 InvCurViewProj;
    mat4 PrevViewProj;
    vec4 Params;
    Objet Objets[96];
};

layout(location = 0) out vec2 texCoord;
layout(location = 1) flat out int objet;

void main() {
    objet = gl_VertexID / 6;
    int s = gl_VertexID % 6;
    vec4 e = Objets[objet].ecran;
    vec2 p = vec2(s == 1 || s == 2 || s == 4 ? e.z : e.x, s == 2 || s == 4 || s == 5 ? e.w : e.y);
    texCoord = p * 0.5 + 0.5;
    gl_Position = vec4(p, 0.0, 1.0);
}

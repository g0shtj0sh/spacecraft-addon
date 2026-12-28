#version 330
#extension GL_ARB_separate_shader_objects : require

// Mouvement propre des vaisseaux et des entités. Sortie : xy = position d'avant - position actuelle (en UV), w = 1 là où un objet couvre le pixel.

struct Objet {
    vec4 avant[3];   // lignes : point relatif à la caméra -> point d'avant, relatif à la caméra d'avant
    vec4 local[3];   // lignes : point relatif à la caméra -> repère de l'objet
    vec4 mini;       // boîte locale ; w = début des cases pleines, -1 sans carte
    vec4 maxi;
    vec4 ecran;
};

uniform sampler2D InDepth;
uniform usamplerBuffer Cases;

layout(std140) uniform Mouvement {
    mat4 InvCurViewProj;
    mat4 PrevViewProj;
    vec4 Params;     // profondeur 0..1, à l'endroit (proche = 0)
    Objet Objets[96];
};

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in int objet;
layout(location = 0) out vec4 fragColor;

const float ENFONCE = 0.05;   // la surface vue est au bord de sa case : on regarde juste derrière
const float DEBORDE = 0.2;    // un modèle peut dépasser un peu de sa case
const float JUSTE = 0.02;     // la surface vue est exactement au bord de la boîte

bool pleine(int debut, ivec3 taille, vec3 p) {
    ivec3 c = ivec3(floor(p));
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, taille))) return false;
    int i = (c.z * taille.y + c.y) * taille.x + c.x;
    return ((texelFetch(Cases, debut + (i >> 5)).r >> uint(i & 31)) & 1u) != 0u;
}

vec3 appliquer(vec4 l0, vec4 l1, vec4 l2, vec3 p) {
    vec4 h = vec4(p, 1.0);
    return vec3(dot(l0, h), dot(l1, h), dot(l2, h));
}

bool couvre(int i, vec3 rel) {
    vec3 p = appliquer(Objets[i].local[0], Objets[i].local[1], Objets[i].local[2], rel);
    vec3 mini = Objets[i].mini.xyz, maxi = Objets[i].maxi.xyz;
    int debut = int(Objets[i].mini.w);
    if (debut < 0) return all(greaterThanEqual(p, mini - JUSTE)) && all(lessThanEqual(p, maxi + JUSTE));
    if (any(lessThan(p, mini - DEBORDE)) || any(greaterThan(p, maxi + DEBORDE))) return false;
    vec3 vue = normalize(rel);
    vec3 v = vec3(dot(Objets[i].local[0].xyz, vue), dot(Objets[i].local[1].xyz, vue), dot(Objets[i].local[2].xyz, vue));
    ivec3 taille = ivec3(maxi - mini + 0.5);
    p -= mini;
    return pleine(debut, taille, p + v * ENFONCE) || pleine(debut, taille, p)
        || pleine(debut, taille, p + vec3(DEBORDE, 0.0, 0.0)) || pleine(debut, taille, p - vec3(DEBORDE, 0.0, 0.0))
        || pleine(debut, taille, p + vec3(0.0, DEBORDE, 0.0)) || pleine(debut, taille, p - vec3(0.0, DEBORDE, 0.0))
        || pleine(debut, taille, p + vec3(0.0, 0.0, DEBORDE)) || pleine(debut, taille, p - vec3(0.0, 0.0, DEBORDE));
}

void main() {
    float d = texture(InDepth, texCoord).r;
    if (Params.y > 0.5 ? d >= 1.0 : d <= 0.0) discard;   // ciel
    float ndcZ = Params.x > 0.5 ? d : d * 2.0 - 1.0;
    vec4 h = InvCurViewProj * vec4(texCoord * 2.0 - 1.0, ndcZ, 1.0);
    if (abs(h.w) <= 1e-8) discard;
    vec3 rel = h.xyz / h.w;
    if (!couvre(objet, rel)) discard;
    vec4 clip = PrevViewProj * vec4(appliquer(Objets[objet].avant[0], Objets[objet].avant[1], Objets[objet].avant[2], rel), 1.0);
    // Derrière la caméra à l'image d'avant : un mouvement hors écran fait jeter l'historique de ce pixel.
    vec2 mouvement = clip.w > 0.0 ? clip.xy / clip.w * 0.5 + 0.5 - texCoord : vec2(4.0);
    fragColor = vec4(clamp(mouvement, -4.0, 4.0), 0.0, 1.0);
}

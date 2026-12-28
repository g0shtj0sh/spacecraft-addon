#version 330
#extension GL_ARB_separate_shader_objects : require

// Mode Intégré : ajoute la petite image du moment à la mémoire des images d'avant, à la taille de l'écran.
// Chaque petite image est dessinée avec un décalage différent de moins d'un point : au fil des images, chaque pixel d'écran reçoit de vraies
// mesures prises tout près de son centre. Sortie : couleur, et dans a la quantité de mesures reçues (sur MESURES_MAX).

uniform sampler2D Image;       // petite image, décalée
uniform sampler2D Profondeur;
uniform sampler2D ObjMotion;
uniform sampler2D Memoire;     // sortie de l'image d'avant

layout(std140) uniform MemoireConfig {
    mat4 InvCurViewProj;   // sans décalage
    mat4 PrevViewProj;
    vec4 CameraDelta;      // w : proximité au-delà de laquelle c'est la main, 0 si elle n'est pas dans l'image
    vec4 Tailles;          // petite image, écran
    vec4 Reglages;         // décalage en points, mémoire utilisable, profondeur 0..1
    vec4 Sens;             // x : 1 si la profondeur est à l'endroit (proche = 0), ce que fait Iris avec un shader
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float MESURES_MAX = 16.0;
const float LISSAGE = 5.0;      // plus grand : couleur du moment plus nette, moins lissée
const float MESURE = 3.0;       // plus grand : seuls les points tout près du pixel comptent
const float SEUIL = 0.01;       // écart de couleur moyenne qui annonce une nouveauté
const float CONTRASTE = 0.4;    // écart toléré là où l'image est déjà contrastée

float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
vec3 versY(vec3 c) { return vec3(0.25 * c.r + 0.5 * c.g + 0.25 * c.b, 0.5 * c.r - 0.5 * c.b, -0.25 * c.r + 0.5 * c.g - 0.25 * c.b); }
vec3 versRvb(vec3 c) { return vec3(c.x + c.y - c.z, c.x + c.z, c.x - c.y - c.z); }

// Catmull-Rom en cinq lectures lissées : la mémoire reste nette quand elle est relue entre deux pixels.
vec4 relire(vec2 uv) {
    vec2 taille = Tailles.zw, p = uv * taille, c = floor(p - 0.5) + 0.5, f = p - c;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f)), w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f)), w3 = f * f * (-0.5 + 0.5 * f), w12 = w1 + w2;
    vec2 a = (c - 1.0) / taille, m = (c + w2 / w12) / taille, b = (c + 2.0) / taille;
    float haut = w12.x * w0.y, gauche = w0.x * w12.y, centre = w12.x * w12.y, droite = w3.x * w12.y, bas = w12.x * w3.y;
    vec4 r = texture(Memoire, vec2(m.x, a.y)) * haut + texture(Memoire, vec2(a.x, m.y)) * gauche + texture(Memoire, m) * centre
        + texture(Memoire, vec2(b.x, m.y)) * droite + texture(Memoire, vec2(m.x, b.y)) * bas;
    return max(r / (haut + gauche + centre + droite + bas), 0.0);
}

void main() {
    ivec2 taille = ivec2(Tailles.xy), limite = taille - 1;
    vec2 p = texCoord * Tailles.xy + Reglages.xy;
    ivec2 q = clamp(ivec2(floor(p)), ivec2(0), limite);
    vec2 f = p - (vec2(q) + 0.5);
    float rapport = Tailles.w / Tailles.y;

    vec3 somme = vec3(0.0), m1 = vec3(0.0), m2 = vec3(0.0), mn = vec3(1e9), mx = vec3(-1e9);
    float poids = 0.0, plein = 0.0, pres = -1.0;
    ivec2 devant = q;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        ivec2 i = clamp(q + ivec2(x, y), ivec2(0), limite);
        vec3 c = texelFetch(Image, i, 0).rgb, yc = versY(c);
        vec2 d = vec2(x, y) - f;
        float d2 = dot(d, d);
        // Couleur du moment : lissage étroit entre les points voisins.
        float w = exp(-LISSAGE * d2);
        somme += c * w;
        poids += w;
        // Valeur de la mesure : forte si un vrai point tombe près du centre de ce pixel d'écran.
        plein = max(plein, exp(-MESURE * d2 * rapport * rapport));
        m1 += yc; m2 += yc * yc;
        mn = min(mn, yc); mx = max(mx, yc);
        // Le mouvement suivi est celui de la surface la plus proche : le bord d'un vaisseau bouge avec lui.
        float z = texelFetch(Profondeur, i, 0).r;
        if (Sens.x > 0.5) z = 1.0 - z;   // proche = 1, ciel = 0
        if (z > pres) { pres = z; devant = i; }
    }
    vec3 actuel = somme / poids;
    m1 /= 9.0;
    vec3 ecart = sqrt(max(m2 / 9.0 - m1 * m1, 0.0));

    vec2 avant = texCoord;
    bool valide = Reglages.z > 0.5;
    if (CameraDelta.w <= 0.0 || pres <= CameraDelta.w) {
        vec4 objet = texelFetch(ObjMotion, devant, 0);
        if (objet.a > 0.5) avant += objet.xy;
        else {
            float z = max(pres, 1e-7);
            if (Sens.x > 0.5) z = 1.0 - z;
            vec4 h = InvCurViewProj * vec4(texCoord * 2.0 - 1.0, Reglages.w > 0.5 ? z : z * 2.0 - 1.0, 1.0);
            // Le ciel est à l'infini : seule la rotation de la caméra le déplace.
            vec3 rel = h.xyz / h.w + (pres > 0.0 ? CameraDelta.xyz : vec3(0.0));
            vec4 c = PrevViewProj * vec4(rel, 1.0);
            if (c.w > 0.0) avant = c.xy / c.w * 0.5 + 0.5;
            else valide = false;
        }
    }
    if (any(lessThan(avant, vec2(0.0))) || any(greaterThan(avant, vec2(1.0)))) valide = false;
    if (!valide) {
        fragColor = vec4(actuel, plein / MESURES_MAX);
        return;
    }

    vec4 passe = relire(avant);
    float mesures = passe.a * MESURES_MAX;
    vec2 pas = 0.75 / Tailles.xy;
    vec3 t0 = versY(texture(Memoire, avant + pas).rgb), t1 = versY(texture(Memoire, avant - pas).rgb);
    vec3 t2 = versY(texture(Memoire, avant + vec2(pas.x, -pas.y)).rgb), t3 = versY(texture(Memoire, avant + vec2(-pas.x, pas.y)).rgb);
    vec3 autour = 0.25 * (t0 + t1 + t2 + t3);

    // Un détail plus fin qu'un point manque dans certaines images sans avoir disparu : la moyenne autour change peu pour un endroit aussi contrasté.
    // Une vraie nouveauté (flamme, écran qui change, décor découvert) change cette moyenne : la mémoire est alors ramenée au présent.
    float contraste = length(ecart) + 0.5 * length(max(max(t0, t1), max(t2, t3)) - min(min(t0, t1), min(t2, t3)));
    float nouveau = smoothstep(SEUIL, 3.0 * SEUIL, length(autour - m1) - CONTRASTE * contraste);
    float bouge = smoothstep(0.1, 1.5, length((avant - texCoord) * Tailles.zw));
    vec3 h = versY(passe.rgb);
    float large = mix(3.0, 1.0, max(nouveau, 0.6 * bouge));
    vec3 borne = clamp(h, max(mn - 0.02, m1 - large * ecart) , min(mx + 0.02, m1 + large * ecart));
    float force = max(nouveau, mix(0.12, 0.7, bouge));
    vec3 garde = mix(h, borne, force);
    mesures *= 1.0 - 0.85 * nouveau;
    mesures = min(mesures, mix(MESURES_MAX - 1.0, 5.0, bouge));

    float total = mesures + plein + 0.02;
    vec3 r = mix(versRvb(garde), actuel, (plein + 0.02) / total);
    fragColor = vec4(clamp(r, 0.0, 1.0), min(total / MESURES_MAX, 1.0));
}

#version 330
#moj_import <minecraft:dynamictransforms.glsl>
uniform sampler2D Decor;
uniform sampler2D Masque;
in vec2 texCoord;
out vec4 fragColor;
vec4 lire(ivec2 p, ivec2 t) { return texelFetch(Masque, clamp(p, ivec2(0), t - 1), 0); }
void main() {
    ivec2 t = textureSize(Masque, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec4 m = lire(p, t);
    if (m.w <= 0.0) discard;
    float force = length(m.xyz);
    float eclat = clamp(force - 1.0, 0.0, 1.0);
    vec3 n = m.xyz / force;
    float temps = ColorModulator.y;
    float ecart = max(1.0, float(t.y) / 540.0);
    // bords : silhouette (rien a cote) et marches de la coque (distance ou orientation qui change)
    float silhouette = 0.0, arete = 0.0;
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.785398;
        vec4 v = lire(p + ivec2(round(vec2(cos(a), sin(a)) * ecart * 1.5)), t);
        if (v.w <= 0.0) silhouette += 0.125;
        else { arete += 0.125 * step(0.35 + m.w * 0.012, abs(v.w - m.w)); arete += 0.05 * (1.0 - clamp(dot(normalize(v.xyz), n), 0.0, 1.0)); }
    }
    // decor deforme : plus on est pres, plus l'image glisse ; ondulation lente
    vec2 ratio = vec2(float(t.y) / float(t.x), 1.0);
    vec2 onde = vec2(sin(gl_FragCoord.y / ecart * 0.045 + temps * 1.7), cos(gl_FragCoord.x / ecart * 0.038 - temps * 1.3));
    vec2 glisse = (n.xy * clamp(0.9 / m.w, 0.012, 0.055) + onde * 0.0022 + n.xy * eclat * 0.03) * ratio;
    vec3 c;
    c.r = texture(Decor, texCoord - glisse * 0.88).r;
    c.g = texture(Decor, texCoord - glisse).g;
    c.b = texture(Decor, texCoord - glisse * 1.12).b;
    // lumiere rasante : les faces de biais prennent un leger reflet du decor
    float biais = pow(1.0 - clamp(n.z, 0.0, 1.0), 2.5);
    float clair = dot(c, vec3(0.3, 0.59, 0.11));
    vec3 teinte = vec3(0.72, 0.88, 1.0);
    c = c * (1.0 - 0.10 * biais) + teinte * biais * (0.025 + 0.06 * clair);
    float bord = clamp(silhouette * 1.4, 0.0, 1.0) * (0.75 + 0.25 * sin(temps * 2.0 + (gl_FragCoord.x + gl_FragCoord.y) / ecart * 0.03));
    c += teinte * (bord * (0.16 + 0.30 * clair) + clamp(arete, 0.0, 1.0) * (0.05 + 0.10 * clair));
    c += vec3(0.35, 0.80, 1.0) * eclat * eclat * 0.9;
    fragColor = vec4(c, 1.0);
}
